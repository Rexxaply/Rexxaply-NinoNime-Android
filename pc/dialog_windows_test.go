package main

import (
	"testing"
	"time"
	"unsafe"
)

// Pop-up update sungguhan: di pojok kanan bawah, di atas jendela lain, dan tombol bawaannya "Nanti".
func TestUpdatePopup(t *testing.T) {
	find := user32.NewProc("FindWindowW")
	style := user32.NewProc("GetWindowLongW")
	answer := make(chan bool, 1)
	go func() { answer <- askUpdate("0.1", "0.2", []string{"Baru: uji"}, false, true) }()
	var hwnd uintptr
	for i := 0; i < 100 && hwnd == 0; i++ {
		time.Sleep(100 * time.Millisecond)
		hwnd, _, _ = find.Call(0, uintptr(unsafe.Pointer(u16("NinoNime PC"))))
	}
	if hwnd == 0 {
		t.Fatal("pop-up tidak muncul")
	}
	time.Sleep(time.Second)
	var win, area winRect
	pGetWindowRect.Call(hwnd, uintptr(unsafe.Pointer(&win)))
	pSystemParams.Call(0x30, 0, uintptr(unsafe.Pointer(&area)), 0)
	t.Log("jendela", win, "layar", area)
	if dx, dy := area.right-win.right, area.bottom-win.bottom; dx < 0 || dx > 40 || dy < 0 || dy > 40 {
		t.Error("tidak di pojok kanan bawah")
	}
	index := -20
	if ex, _, _ := style.Call(hwnd, uintptr(index)); ex&0x8 == 0 {
		t.Error("tidak selalu di atas")
	}
	pPostMessage.Call(hwnd, 0x100, 0x0D, 0) // Enter
	select {
	case yes := <-answer:
		if yes {
			t.Error("Enter berarti Update sekarang")
		}
	case <-time.After(3 * time.Second):
		pPostMessage.Call(hwnd, tdmClick, idLater, 0)
		if <-answer {
			t.Error("Nanti dibaca sebagai update")
		}
	}
}
