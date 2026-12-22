package cast

import (
	"net/http"
	"net/http/httptest"
	"os"
	"syscall"
	"testing"
	"time"
	"unsafe"
)

type mouseInput struct {
	kind          uint32
	_             uint32
	dx, dy        int32
	data, flags   uint32
	at, _         uint32
	extra, extra2 uintptr
}

// Sementara: cara menggeser kursor mana yang sampai ke mpv di Windows asli.
func TestCursorMethods(t *testing.T) {
	bin := os.Getenv("NINO_MPV")
	if bin == "" {
		t.Skip()
	}
	sendInput, metrics, fg := user32.NewProc("SendInput"), user32.NewProc("GetSystemMetrics"), user32.NewProc("GetForegroundWindow")
	title, class, post, mouse := user32.NewProc("GetWindowTextW"), user32.NewProc("GetClassNameW"), user32.NewProc("PostMessageW"), user32.NewProc("mouse_event")
	name := func(h uintptr) string {
		a, b := make([]uint16, 120), make([]uint16, 120)
		title.Call(h, uintptr(unsafe.Pointer(&a[0])), 120)
		class.Call(h, uintptr(unsafe.Pointer(&b[0])), 120)
		return syscall.UTF16ToString(a) + " / " + syscall.UTF16ToString(b)
	}
	m := func(i int) uintptr { v, _, _ := metrics.Call(uintptr(i)); return v }
	t.Log("mouse ada:", m(19), "tombol:", m(43), "layar:", m(0), m(1), "remote:", m(0x1000), "ukuran input:", unsafe.Sizeof(mouseInput{}))
	srv := httptest.NewTLSServer(http.FileServer(http.Dir("testdata")))
	defer srv.Close()
	app, c := newApp(t, bin)
	app.Player.ExtraArgs = []string{"--ao=null", "--tls-verify=no", "--loop-file=inf"}
	app.Player.noNudge = true
	if err := c.Pair(app.Store.NewCode(), "HP"); err != nil {
		t.Fatal(err)
	}
	setCursorPos.Call(300, 300)
	if err := c.Call("POST", "/v1/play", Payload{V: 1, Title: "Uji", URL: srv.URL + "/seg0.ts"}, nil); err != nil {
		t.Fatal(err)
	}
	var hwnd uintptr
	show := func(what string) {
		time.Sleep(250 * time.Millisecond)
		raw, err := app.Player.c.cmd("get_property", "mouse-pos")
		at, drawn := cursorState()
		w, _, _ := windowAt.Call(uintptr(uint32(at[0])) | uintptr(uint32(at[1]))<<32)
		f, _, _ := fg.Call()
		t.Log(what, "| mpv:", string(raw), err, "| kursor:", at, drawn, "| jendela di bawahnya:", name(w), w == hwnd, "| depan:", name(f), f == hwnd)
	}
	show("sesaat")
	wait(t, c, "putar", func(s State) bool { return s.State == "playing" })
	raw, _ := app.Player.c.cmd("get_property", "window-id")
	for _, d := range raw {
		if d >= '0' && d <= '9' {
			hwnd = hwnd*10 + uintptr(d-'0')
		}
	}
	show("main")
	time.Sleep(2 * time.Second)
	show("2 dtk")
	setCursorPos.Call(310, 300)
	show("SetCursorPos")
	mouse.Call(1, 5, 0, 0, 0)
	show("mouse_event relatif")
	abs := func(x, y uintptr) uintptr {
		in := mouseInput{dx: int32((x*65536 + 32768) / m(0)), dy: int32((y*65536 + 32768) / m(1)), flags: 0x8001}
		n, _, _ := sendInput.Call(1, uintptr(unsafe.Pointer(&in)), 40)
		return n
	}
	n := abs(330, 300)
	show("SendInput mutlak")
	t.Log("SendInput membalas", n)
	setCursorPos.Call(340, 300)
	show("SetCursorPos sesudah SendInput")
	post.Call(hwnd, 0x200, 0, 350|300<<16)
	show("PostMessage")
	time.Sleep(1500 * time.Millisecond)
	show("diam")
	t.Fail()
}
