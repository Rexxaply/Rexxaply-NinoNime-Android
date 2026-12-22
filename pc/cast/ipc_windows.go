package cast

import (
	"io"
	"os/exec"
	"sync"
	"syscall"
	"time"
	"unsafe"
)

func pipeName(id string) string { return `\\.\pipe\ninonime-mpv-` + id }

var (
	kernel32            = syscall.NewLazyDLL("kernel32.dll")
	createEvent         = kernel32.NewProc("CreateEventW")
	getOverlappedResult = kernel32.NewProc("GetOverlappedResult")
)

// winPipe memakai I/O overlapped: pada handle biasa, baca yang sedang menunggu akan menahan semua tulisan.
type winPipe struct {
	h      syscall.Handle
	rEv    syscall.Handle
	wEv    syscall.Handle
	closer sync.Once
}

func dialPipe(name string) (io.ReadWriteCloser, error) {
	p, err := syscall.UTF16PtrFromString(name)
	if err != nil {
		return nil, err
	}
	const securitySQOSPresent = 0x00100000 // tanpa bit impersonation: server pipa tidak bisa memakai identitas kita
	h, err := syscall.CreateFile(p, syscall.GENERIC_READ|syscall.GENERIC_WRITE, 0, nil, syscall.OPEN_EXISTING, syscall.FILE_FLAG_OVERLAPPED|securitySQOSPresent, 0)
	if err != nil {
		return nil, err
	}
	w := &winPipe{h: h}
	for _, ev := range []*syscall.Handle{&w.rEv, &w.wEv} {
		r, _, e := createEvent.Call(0, 1, 0, 0)
		if r == 0 {
			w.Close()
			return nil, e
		}
		*ev = syscall.Handle(r)
	}
	return w, nil
}

func (w *winPipe) wait(err error, o *syscall.Overlapped) (int, error) {
	if err != nil && err != syscall.ERROR_IO_PENDING {
		return 0, err
	}
	var n uint32
	r, _, e := getOverlappedResult.Call(uintptr(w.h), uintptr(unsafe.Pointer(o)), uintptr(unsafe.Pointer(&n)), 1)
	if r == 0 {
		return int(n), e
	}
	return int(n), nil
}

func (w *winPipe) Read(b []byte) (int, error) {
	if len(b) == 0 {
		return 0, nil
	}
	o := &syscall.Overlapped{HEvent: w.rEv}
	n, err := w.wait(syscall.ReadFile(w.h, b, nil, o), o)
	if err == nil && n == 0 {
		return 0, io.EOF
	}
	return n, err
}

func (w *winPipe) Write(b []byte) (int, error) {
	total := 0
	for total < len(b) {
		o := &syscall.Overlapped{HEvent: w.wEv}
		n, err := w.wait(syscall.WriteFile(w.h, b[total:], nil, o), o)
		if err != nil {
			return total, err
		}
		total += n
	}
	return total, nil
}

func (w *winPipe) Close() error {
	w.closer.Do(func() { _ = syscall.CancelIoEx(w.h, nil); _ = syscall.CloseHandle(w.h) })
	return nil
}

func hideConsole(c *exec.Cmd) {
	c.SysProcAttr = &syscall.SysProcAttr{CreationFlags: 0x08000000} // CREATE_NO_WINDOW
}

func ptr(p *uint16) uintptr { return uintptr(unsafe.Pointer(p)) }

var (
	user32        = syscall.NewLazyDLL("user32.dll")
	setForeground = user32.NewProc("SetForegroundWindow")
	getForeground = user32.NewProc("GetForegroundWindow")
	sendInput     = user32.NewProc("SendInput")
	postMessage   = user32.NewProc("PostMessageW")
	keybdEvent    = user32.NewProc("keybd_event")
	getCursorInfo = user32.NewProc("GetCursorInfo")
	getCursorPos  = user32.NewProc("GetCursorPos")
	setCursorPos  = user32.NewProc("SetCursorPos")
	windowAt      = user32.NewProc("WindowFromPoint")
	getAncestor   = user32.NewProc("GetAncestor")
)

// focusWindow: Windows hanya mengizinkan pindah fokus dari program yang baru menerima masukan, jadi dikirim masukan mouse kosong dulu.
func focusWindow(hwnd uintptr) bool {
	var empty [40]byte // INPUT jenis mouse tanpa gerak dan tanpa tombol
	sendInput.Call(1, uintptr(unsafe.Pointer(&empty)), unsafe.Sizeof(empty))
	setForeground.Call(hwnd)
	if inFront(hwnd) {
		return true
	}
	altFocus(hwnd)
	return inFront(hwnd)
}

func inFront(hwnd uintptr) bool {
	time.Sleep(50 * time.Millisecond)
	now, _, _ := getForeground.Call()
	return now == hwnd
}

// altFocus: cadangan dengan tombol Alt. Alt juga membuka mode menu, dan selama itu jendela mengabaikan mouse (kursor tidak bisa
// disembunyikan), jadi mode itu langsung dibatalkan.
func altFocus(hwnd uintptr) {
	const alt, up, wmCancelMode = 0x12, 0x2, 0x1F
	keybdEvent.Call(alt, 0, 0, 0)
	setForeground.Call(hwnd)
	keybdEvent.Call(alt, 0, up, 0)
	time.Sleep(100 * time.Millisecond)
	postMessage.Call(hwnd, wmCancelMode, 0, 0)
}

// cursorState: letak kursor, dan apakah ia sedang digambar di layar.
func cursorState() ([2]int32, bool) {
	var ci struct {
		size, flags uint32
		cursor      uintptr
		pt          [2]int32
	}
	ci.size = uint32(unsafe.Sizeof(ci))
	ok, _, _ := getCursorInfo.Call(uintptr(unsafe.Pointer(&ci)))
	return ci.pt, ok != 0 && ci.flags&1 != 0 && ci.cursor != 0
}

// cursorOver: letak kursor, dan apakah ia terlihat di atas jendela itu.
func cursorOver(hwnd uintptr) ([2]int32, bool) {
	at, shown := cursorState()
	if !shown {
		return at, false
	}
	w, _, _ := windowAt.Call(uintptr(uint32(at[0])) | uintptr(uint32(at[1]))<<32) // POINT dikirim sebagai satu nilai 8 byte
	root, _, _ := getAncestor.Call(w, 2)
	return at, w != 0 && root == hwnd
}

func nudgeCursor(at [2]int32) {
	set := func(x int32) [2]int32 {
		var now [2]int32
		setCursorPos.Call(uintptr(x), uintptr(at[1]))
		getCursorPos.Call(uintptr(unsafe.Pointer(&now)))
		return now
	}
	if set(at[0]+1) == at { // sudah di tepi kanan
		set(at[0] - 1)
	}
	time.Sleep(40 * time.Millisecond)
	set(at[0])
}
