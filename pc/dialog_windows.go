package main

import (
	"encoding/binary"
	"runtime"
	"strings"
	"syscall"
	"unsafe"
)

// Dialog update memakai TaskDialog bawaan Windows (tombol berlabel sendiri + bilah kemajuan).

var pTaskDialog = syscall.NewLazyDLL("comctl32.dll").NewProc("TaskDialogIndirect")

const (
	tdUseIcon     = 0x2
	tdCancelable  = 0x8
	tdProgressBar = 0x200
	tdTimer       = 0x800
	tdForeground  = 0x10000
	tdSizeToText  = 0x1000000

	tdnCreated  = 0
	tdnTimer    = 4
	tdmClick    = 0x400 + 102
	tdmProgress = 0x400 + 106
	idCancel    = 2
	idUpdate    = 100
	idLater     = 101
)

type taskButton struct {
	id   int32
	text string
}

// Hanya satu dialog yang tampil pada satu waktu (updates.open), jadi cukup satu callback untuk selamanya.
var (
	onTimer      func(hwnd uintptr)
	atCorner     bool // muncul sendiri: di pojok kanan bawah, tidak merebut papan ketik
	taskCallback = syscall.NewCallback(func(hwnd, msg, wp, lp, data uintptr) uintptr {
		switch {
		case msg == tdnCreated:
			raise(hwnd, atCorner)
		case msg == tdnTimer && onTimer != nil:
			onTimer(hwnd)
		}
		return 0
	})
)

type winRect struct{ left, top, right, bottom int32 }

// raise menaruh dialog di atas semua jendela lain: aplikasi yang berjalan di latar tidak selalu boleh maju ke depan, jadi tanpa ini dialognya
// bisa tertutup. corner = pojok kanan bawah, di atas bilah tugas.
func raise(hwnd uintptr, corner bool) {
	const noSize, noMove, noActivate, workArea, gap = 0x1, 0x2, 0x10, 0x30, 16
	flags := uintptr(noSize | noMove | noActivate)
	var x, y int32
	var win, area winRect
	if corner {
		a, _, _ := pGetWindowRect.Call(hwnd, uintptr(unsafe.Pointer(&win)))
		b, _, _ := pSystemParams.Call(workArea, 0, uintptr(unsafe.Pointer(&area)), 0)
		if a != 0 && b != 0 {
			flags = noSize | noActivate
			x, y = max(area.left, area.right-(win.right-win.left)-gap), max(area.top, area.bottom-(win.bottom-win.top)-gap)
		}
	}
	pSetWindowPos.Call(hwnd, ^uintptr(0), uintptr(x), uintptr(y), 0, 0, flags) // -1 = selalu di atas
}

// taskDialog menyusun TASKDIALOGCONFIG (dipadatkan 1 byte, jadi tidak bisa memakai struct Go). ok=false bila tidak tersedia.
func taskDialog(title, text string, flags uint32, buttons []taskButton) (id int32, ok bool) {
	if pTaskDialog.Find() != nil {
		return 0, false
	}
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	var keep []any
	str := func(s string) uint64 { p := u16(s); keep = append(keep, p); return uint64(uintptr(unsafe.Pointer(p))) }
	le := binary.LittleEndian
	btn := make([]byte, 12*len(buttons)+1)
	for i, b := range buttons {
		le.PutUint32(btn[12*i:], uint32(b.id))
		le.PutUint64(btn[12*i+4:], str(b.text))
	}
	c := make([]byte, 160)
	le.PutUint32(c[0:], 160)
	flags |= tdSizeToText
	if atCorner {
		le.PutUint32(c[72:], idLater) // Enter yang sedang diketik di aplikasi lain tidak boleh berarti "Update sekarang"
	} else {
		flags |= tdForeground
	}
	if icon := appIcon.Load(); icon != 0 {
		flags |= tdUseIcon
		le.PutUint64(c[36:], uint64(icon))
	}
	le.PutUint32(c[20:], flags)
	le.PutUint64(c[28:], str("NinoNime PC"))
	le.PutUint64(c[44:], str(title))
	le.PutUint64(c[52:], str(text))
	le.PutUint32(c[60:], uint32(len(buttons)))
	le.PutUint64(c[64:], uint64(uintptr(unsafe.Pointer(&btn[0]))))
	le.PutUint64(c[140:], uint64(taskCallback))
	r, _, _ := pTaskDialog.Call(uintptr(unsafe.Pointer(&c[0])), uintptr(unsafe.Pointer(&id)), 0, 0)
	runtime.KeepAlive(keep)
	runtime.KeepAlive(btn)
	return id, r == 0
}

func askUpdate(cur, next string, notes []string, playing, corner bool) bool {
	atCorner = corner
	defer func() { atCorner = false }()
	title := "Update tersedia: NinoNime PC " + next
	text := "Versi yang terpasang: " + cur
	if len(notes) > 0 {
		text += "\n\n• " + strings.Join(notes[:min(len(notes), 10)], "\n• ")
	}
	if playing {
		text += "\n\nPemutaran akan dihentikan sebentar."
	}
	id, ok := taskDialog(title, text, tdCancelable, []taskButton{{idUpdate, "Update sekarang"}, {idLater, "Nanti"}})
	if !ok {
		return box(title+"\n\n"+text+"\n\nUpdate sekarang?", mbYesNo|mbQuestion) == idYes
	}
	return id == idUpdate
}

// showProgress menjalankan run sambil menampilkan kemajuannya; tombol Batal memanggil cancel.
func showProgress(title string, percent func() int, cancel func(), run func() error) error {
	done := make(chan error, 1)
	go func() { done <- run() }()
	var err error
	finished := false
	onTimer = func(hwnd uintptr) {
		pPostMessage.Call(hwnd, tdmProgress, uintptr(percent()), 0)
		select {
		case err = <-done:
			finished = true
			pPostMessage.Call(hwnd, tdmClick, idCancel, 0)
		default:
		}
	}
	defer func() { onTimer = nil }()
	_, ok := taskDialog(title, "Aplikasi akan terbuka lagi sendiri setelah selesai.", tdProgressBar|tdTimer|tdCancelable, []taskButton{{idCancel, "Batal"}})
	if finished {
		return err
	}
	if ok { // ditutup sebelum selesai = batal
		cancel()
	}
	return <-done
}
