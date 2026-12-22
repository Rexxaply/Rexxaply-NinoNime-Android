package main

import (
	"fmt"
	"os"
	"runtime"
	"sync/atomic"
	"syscall"
	"unsafe"
)

// Ikon di dekat jam + menunya, langsung lewat Win32 (tanpa pustaka tambahan).

var (
	user32  = syscall.NewLazyDLL("user32.dll")
	shell32 = syscall.NewLazyDLL("shell32.dll")
	kernel  = syscall.NewLazyDLL("kernel32.dll")

	pMessageBox      = user32.NewProc("MessageBoxW")
	pRegisterClass   = user32.NewProc("RegisterClassExW")
	pCreateWindow    = user32.NewProc("CreateWindowExW")
	pDefWindowProc   = user32.NewProc("DefWindowProcW")
	pGetMessage      = user32.NewProc("GetMessageW")
	pTranslate       = user32.NewProc("TranslateMessage")
	pDispatch        = user32.NewProc("DispatchMessageW")
	pPostQuit        = user32.NewProc("PostQuitMessage")
	pCreatePopupMenu = user32.NewProc("CreatePopupMenu")
	pAppendMenu      = user32.NewProc("AppendMenuW")
	pTrackPopupMenu  = user32.NewProc("TrackPopupMenu")
	pDestroyMenu     = user32.NewProc("DestroyMenu")
	pGetCursorPos    = user32.NewProc("GetCursorPos")
	pSetForeground   = user32.NewProc("SetForegroundWindow")
	pLoadIcon        = user32.NewProc("LoadIconW")
	pRegisterMsg     = user32.NewProc("RegisterWindowMessageW")
	pPostMessage     = user32.NewProc("PostMessageW")
	pSetWindowPos    = user32.NewProc("SetWindowPos")
	pGetWindowRect   = user32.NewProc("GetWindowRect")
	pSystemParams    = user32.NewProc("SystemParametersInfoW")
	pNotifyIcon      = shell32.NewProc("Shell_NotifyIconW")
	pGetModule       = kernel.NewProc("GetModuleHandleW")
)

const (
	wmDestroy  = 0x0002
	wmClose    = 0x0010
	wmEndSess  = 0x0016
	wmTray     = 0x8001
	wmLeftUp   = 0x0202
	wmRightUp  = 0x0205
	mbInfo     = 0x40
	mbYesNo    = 0x04
	mbQuestion = 0x20
	mbFront    = 0x10000
	idYes      = 6
)

type wndClass struct {
	size, style                        uint32
	proc                               uintptr
	clsExtra, wndExtra                 int32
	instance, icon, cursor, background uintptr
	menu, name                         *uint16
	iconSm                             uintptr
}

type notifyIcon struct {
	size             uint32
	hwnd             uintptr
	id, flags, msg   uint32
	icon             uintptr
	tip              [128]uint16
	state, stateMask uint32
	info             [256]uint16
	version          uint32
	infoTitle        [64]uint16
	infoFlags        uint32
	guid             [16]byte
	balloonIcon      uintptr
}

type point struct{ x, y int32 }

type message struct {
	hwnd           uintptr
	id             uint32
	wparam, lparam uintptr
	time           uint32
	pt             point
	private        uint32
}

func u16(s string) *uint16 { p, _ := syscall.UTF16PtrFromString(s); return p }

func box(text string, flags uintptr) uintptr {
	r, _, _ := pMessageBox.Call(0, uintptr(unsafe.Pointer(u16(text))), uintptr(unsafe.Pointer(u16("NinoNime PC"))), flags|mbFront)
	return r
}

func notify(s string) { box(s, mbInfo) }
func fatal(s string)  { notify(s); os.Exit(1) }

var mainWnd, appIcon atomic.Uintptr

func quitUI() { pPostMessage.Call(mainWnd.Load(), wmClose, 0, 0) }

func runUI(u ui) {
	runtime.LockOSThread()
	inst, _, _ := pGetModule.Call(0)
	icon, _, _ := pLoadIcon.Call(inst, 1) // ikon dari sumber daya .exe
	if icon == 0 {
		icon, _, _ = pLoadIcon.Call(0, 32512)
	}
	restarted, _, _ := pRegisterMsg.Call(uintptr(unsafe.Pointer(u16("TaskbarCreated"))))

	var nid notifyIcon
	add := func() { pNotifyIcon.Call(0, uintptr(unsafe.Pointer(&nid))) }
	menu := func(hwnd uintptr) {
		m, _, _ := pCreatePopupMenu.Call()
		item := func(id uintptr, text string, flags uintptr) {
			pAppendMenu.Call(m, flags, id, uintptr(unsafe.Pointer(u16(text))))
		}
		item(0, fmt.Sprintf("NinoNime PC %s · %d HP terhubung", version, u.phones()), 1) // abu-abu
		item(0, "", 0x800)
		item(1, "Pasangkan HP…", 0)
		item(2, "Hentikan pemutaran", 0)
		item(3, "Lupakan semua HP", 0)
		item(5, u.updateText(), 0)
		item(0, "", 0x800)
		item(4, "Keluar", 0)
		var pt point
		pGetCursorPos.Call(uintptr(unsafe.Pointer(&pt)))
		pSetForeground.Call(hwnd) // tanpa ini menu tidak menutup saat mengeklik tempat lain
		id, _, _ := pTrackPopupMenu.Call(m, 0x100|0x20, uintptr(pt.x), uintptr(pt.y), 0, hwnd, 0)
		pDestroyMenu.Call(m)
		switch id {
		case 1:
			go u.pair()
		case 2:
			go u.stop()
		case 3:
			go func() {
				if box("Semua HP harus dipasangkan ulang. Lanjutkan?", mbYesNo|mbQuestion) == idYes {
					if err := u.forget(); err != nil {
						notify("Gagal menyimpan: " + err.Error())
					}
				}
			}()
		case 5:
			go u.update()
		case 4:
			pPostQuit.Call(0)
		}
	}
	proc := syscall.NewCallback(func(hwnd, msg, wp, lp uintptr) uintptr {
		switch {
		case msg == wmTray && (lp == wmRightUp || lp == wmLeftUp):
			menu(hwnd)
			return 0
		case msg == restarted && restarted != 0: // Explorer dimulai ulang: pasang ikonnya lagi
			add()
			return 0
		case msg == wmDestroy || msg == wmEndSess && wp != 0:
			pPostQuit.Call(0)
			return 0
		}
		r, _, _ := pDefWindowProc.Call(hwnd, msg, wp, lp)
		return r
	})
	name := u16("NinoNimePC")
	wc := wndClass{proc: proc, instance: inst, name: name, icon: icon}
	wc.size = uint32(unsafe.Sizeof(wc))
	pRegisterClass.Call(uintptr(unsafe.Pointer(&wc)))
	hwnd, _, err := pCreateWindow.Call(0, uintptr(unsafe.Pointer(name)), uintptr(unsafe.Pointer(name)), 0, 0, 0, 0, 0, 0, 0, inst, 0)
	if hwnd == 0 {
		fatal("Ikon tidak bisa dibuat: " + err.Error())
	}
	nid = notifyIcon{hwnd: hwnd, id: 1, flags: 1 | 2 | 4, msg: wmTray, icon: icon}
	nid.size = uint32(unsafe.Sizeof(nid))
	copy(nid.tip[:], syscall.StringToUTF16("NinoNime PC"))
	add()
	mainWnd.Store(uintptr(hwnd))
	appIcon.Store(uintptr(icon))
	if u.hello != "" {
		tip := nid
		tip.flags = 0x10 // balon
		copy(tip.info[:255], syscall.StringToUTF16(u.hello))
		copy(tip.infoTitle[:63], syscall.StringToUTF16("NinoNime PC"))
		tip.infoFlags = 1
		pNotifyIcon.Call(1, uintptr(unsafe.Pointer(&tip)))
	}
	var m message
	for {
		r, _, _ := pGetMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			break
		}
		pTranslate.Call(uintptr(unsafe.Pointer(&m)))
		pDispatch.Call(uintptr(unsafe.Pointer(&m)))
	}
	pNotifyIcon.Call(2, uintptr(unsafe.Pointer(&nid)))
}
