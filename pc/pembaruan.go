package main

import (
	"context"
	"log"
	"sync/atomic"
	"time"

	"ninonime-pc/update"
)

// Diisi saat dibangun (lihat .github/workflows/pc.yml). updateBase kosong = tanpa update (build lokal).
var (
	version    = "dev"
	updateBase = ""
)

const checkEvery = 2 * time.Hour

// updates menawarkan versi baru: otomatis saat dibuka & tiap 2 jam, atau lewat menu.
type updates struct {
	u     *update.Updater
	busy  func() bool // video diputar / kode pemasangan tampil: jangan diganggu
	quit  func()
	open  atomic.Bool // dialog sedang tampil
	later string      // versi yang ditunda; ditawarkan lagi setelah aplikasi dibuka ulang
}

func (x *updates) auto() {
	time.Sleep(10 * time.Second)
	x.u.Clean()
	if updateBase == "" {
		return
	}
	for {
		if i, err := x.u.Check(context.Background()); err != nil {
			log.Print("cek update: ", err)
		} else if i != nil && i.Version != x.later {
			for x.busy() {
				time.Sleep(20 * time.Second)
			}
			if x.open.CompareAndSwap(false, true) {
				x.offer(i)
				x.open.Store(false)
			}
		}
		time.Sleep(checkEvery)
	}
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
	i, err := x.u.Check(context.Background())
	switch {
	case err != nil:
		log.Print("cek update: ", err)
		notify("Tidak bisa mengecek update. Periksa koneksi internet.")
	case i == nil:
		notify("Kamu sudah memakai versi terbaru (" + version + ").")
	default:
		x.offer(i)
	}
}

func (x *updates) offer(i *update.Info) {
	if !askUpdate(version, i.Version, i.Notes, x.busy()) {
		x.later = i.Version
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
