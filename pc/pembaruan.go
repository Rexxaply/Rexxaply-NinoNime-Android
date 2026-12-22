package main

import (
	"context"
	"log"
	"sync"
	"sync/atomic"
	"time"

	"ninonime-pc/update"
)

// Diisi saat dibangun (lihat .github/workflows/pc.yml). updateBase kosong = tanpa update (build lokal).
var (
	version    = "dev"
	updateBase = ""
)

const (
	checkEvery  = 15 * time.Minute
	retryAfter  = time.Minute      // internet belum tersambung, mis. Windows baru menyala
	remindAfter = 4 * time.Hour    // setelah "Nanti"
	calmFor     = 45 * time.Second // jeda antar-episode bukan berarti selesai menonton
)

// updates menawarkan versi baru: muncul sendiri di pojok layar, atau lewat menu.
type updates struct {
	u       *update.Updater
	busy    func() bool // video diputar / kode pemasangan tampil: jangan diganggu
	quit    func()
	open    atomic.Bool            // dialog sedang tampil
	found   atomic.Pointer[string] // versi baru yang sudah diketahui, untuk tulisan di menu
	mu      sync.Mutex
	later   string // versi yang ditunda
	laterAt time.Time
}

func (x *updates) auto() {
	time.Sleep(5 * time.Second)
	x.u.Clean()
	if updateBase == "" {
		return
	}
	s := schedule{busy: x.busy, check: func() (*update.Info, error) { return x.check() }, offer: x.popup}
	for ; ; time.Sleep(5 * time.Second) {
		s.step(time.Now().Round(0)) // jam dinding: tetap benar setelah laptop ditidurkan
	}
}

// schedule menentukan kapan mengecek dan menawarkan; dipanggil tiap beberapa detik.
type schedule struct {
	busy           func() bool
	check          func() (*update.Info, error)
	offer          func(*update.Info, time.Time)
	next, lastBusy time.Time
	failed         bool
}

func (s *schedule) step(now time.Time) {
	if s.busy() {
		s.lastBusy = now
	}
	if s.next.Sub(now) > checkEvery { // jam PC dimundurkan
		s.next = now
	}
	if d := now.Sub(s.lastBusy); now.Before(s.next) || d >= 0 && d < calmFor {
		return
	}
	i, err := s.check()
	if err != nil {
		if !s.failed {
			log.Print("cek update: ", err)
		}
		s.failed, s.next = true, now.Add(retryAfter)
		return
	}
	s.failed, s.next = false, now.Add(checkEvery)
	if i != nil {
		s.offer(i, now)
	}
}

func (x *updates) check() (*update.Info, error) {
	i, err := x.u.Check(context.Background())
	if err == nil && i != nil {
		x.found.Store(&i.Version)
	} else if err == nil {
		x.found.Store(nil)
	}
	return i, err
}

// due: versi yang ditunda baru ditawarkan lagi setelah remindAfter; versi yang lebih baru langsung.
func (x *updates) due(v string, now time.Time) bool {
	x.mu.Lock()
	defer x.mu.Unlock()
	d := now.Sub(x.laterAt)
	return v != x.later || d < 0 || d >= remindAfter
}

func (x *updates) popup(i *update.Info, now time.Time) {
	if x.due(i.Version, now) && x.open.CompareAndSwap(false, true) {
		defer x.open.Store(false)
		x.offer(i, true)
	}
}

// menuText = tulisan di menu ikon.
func (x *updates) menuText() string {
	if v := x.found.Load(); v != nil {
		return "Update ke versi " + *v
	}
	return "Cek update"
}

func (x *updates) manual() {
	if !x.open.CompareAndSwap(false, true) {
		return
	}
	defer x.open.Store(false)
	if updateBase == "" {
		notify("Versi ini tidak punya update otomatis.")
		return
	}
	i, err := x.check()
	switch {
	case err != nil:
		log.Print("cek update: ", err)
		notify("Tidak bisa mengecek update. Periksa koneksi internet.")
	case i == nil:
		notify("Kamu sudah memakai versi terbaru (" + version + ").")
	default:
		x.offer(i, false)
	}
}

func (x *updates) offer(i *update.Info, corner bool) {
	if !askUpdate(version, i.Version, i.Notes, x.busy(), corner) {
		x.mu.Lock()
		x.later, x.laterAt = i.Version, time.Now().Round(0)
		x.mu.Unlock()
		return
	}
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	err := showProgress("Mengunduh NinoNime PC "+i.Version, x.u.Progress, cancel, func() error { return x.u.Install(ctx, i) })
	switch {
	case err == nil:
		log.Print("diperbarui ke ", i.Version)
		x.quit()
	case ctx.Err() != nil: // dibatalkan pengguna
	default:
		log.Print("update: ", err)
		notify("Update gagal, versi lama tetap dipakai.\n\n" + err.Error())
	}
}
