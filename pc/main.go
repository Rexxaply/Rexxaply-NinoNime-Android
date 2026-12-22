// NinoNime PC: menerima Cast dari aplikasi NinoNime di HP lewat WiFi rumah dan memutarnya dengan mpv.
package main

import (
	"context"
	"flag"
	"fmt"
	"log"
	"net"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"time"

	"ninonime-pc/cast"
	"ninonime-pc/update"
)

func findMPV() string {
	name := "mpv"
	if runtime.GOOS == "windows" {
		name = "mpv.exe"
	}
	if exe, err := os.Executable(); err == nil {
		// hanya mpv yang ikut dipasang; tidak mencari di folder kerja / PATH Windows
		for _, p := range []string{filepath.Join(filepath.Dir(exe), "mpv", name), filepath.Join(filepath.Dir(exe), name)} {
			if st, err := os.Stat(p); err == nil && !st.IsDir() {
				return p
			}
		}
	}
	if runtime.GOOS != "windows" {
		if p, err := exec.LookPath(name); err == nil {
			return p
		}
	}
	return ""
}

// openLog menyambung catatan lama: saat update versi lama dan baru sebentar menulis bersamaan. Yang sudah besar diganti baru.
func openLog(path string) (*os.File, error) {
	if st, err := os.Stat(path); err == nil && st.Size() > 512<<10 {
		_ = os.Rename(path, path+".lama")
	}
	return os.OpenFile(path, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
}

func main() {
	tray := flag.Bool("tray", false, "mulai diam-diam di dekat jam (dipakai saat Windows menyala)")
	dir := flag.String("data", "", "folder data")
	mpvBin := flag.String("mpv", "", "lokasi mpv")
	showVersion := flag.Bool("versi", false, "tulis nomor versi lalu keluar")
	updateNow := flag.Bool("perbarui", false, "pasang versi terbaru tanpa bertanya lalu keluar")
	updated := flag.Bool("diperbarui", false, "dijalankan otomatis setelah update")
	flag.Parse()
	if *showVersion {
		fmt.Println(version)
		return
	}

	if *dir == "" {
		base, err := os.UserConfigDir()
		if err != nil {
			fatal("Folder data tidak ditemukan: " + err.Error())
		}
		*dir = filepath.Join(base, "NinoNime PC")
	}
	store, err := cast.OpenStore(*dir)
	if err != nil {
		fatal("Data NinoNime PC tidak bisa dibuka: " + err.Error())
	}
	if f, err := openLog(filepath.Join(*dir, "log.txt")); err == nil {
		log.SetOutput(f)
		defer f.Close()
	}
	log.Print("NinoNime PC ", version)
	exe, err := os.Executable()
	if err != nil {
		fatal(err.Error())
	}
	up := &updates{u: update.New(updateBase, version, exe, filepath.Join(*dir, "update"))}
	if *updateNow {
		i, err := up.u.Check(context.Background())
		if err == nil && i != nil {
			err = up.u.Install(context.Background(), i)
		}
		log.Print("perbarui: ", i != nil, " ", err)
		if err != nil {
			os.Exit(1)
		}
		return
	}
	bin := *mpvBin
	if bin == "" {
		bin = findMPV()
	}
	if bin == "" {
		fatal("Berkas mpv tidak ditemukan. Pasang ulang NinoNime PC.")
	}
	ln, err := net.Listen("tcp", ":"+strconv.Itoa(cast.HTTPSPort))
	for i := 0; err != nil && *updated && i < 60; i++ { // versi lama mungkin belum selesai menutup diri
		time.Sleep(250 * time.Millisecond)
		ln, err = net.Listen("tcp", ":"+strconv.Itoa(cast.HTTPSPort))
	}
	if err != nil {
		fatal("NinoNime PC sudah berjalan. Lihat ikonnya di dekat jam.")
	}
	udp, err := net.ListenPacket("udp4", ":"+strconv.Itoa(cast.DiscoverPort))
	if err != nil {
		fatal("Port pencarian dipakai aplikasi lain: " + err.Error())
	}
	proxy, err := cast.StartNetProxy(false)
	if err != nil {
		fatal(err.Error())
	}
	host, _ := os.Hostname()
	app := &cast.App{Store: store, Name: host, Player: &cast.Player{Bin: bin, ProxyAddr: proxy.Addr, CacheDir: filepath.Join(*dir, "shader"), ScriptDir: filepath.Join(*dir, "skrip"), Warm: proxy.Warm, Trace: proxy.Trace, Log: func(s string) { log.Print(s) }}}

	pair := func() {
		if err := app.OpenPairing(); err != nil {
			log.Print("kode: ", err)
			notify("Jendela kode tidak bisa dibuka.")
		}
	}

	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan error, 1)
	go func() { done <- app.Serve(ctx, ln, udp) }()
	if store.PhoneCount() == 0 && !*tray && !*updated {
		go pair()
	}
	up.busy, up.quit = app.Player.Busy, quitUI
	go up.auto()
	hello := ""
	if *updated {
		hello = "Sudah diperbarui ke versi " + version
	}
	runUI(ui{pair: pair, stop: func() { app.Player.Stop() }, forget: func() error { return store.Forget("") }, phones: store.PhoneCount, update: up.manual, updateText: up.menuText, hello: hello})
	cancel()
	<-done
	app.Player.Stop()
	proxy.Close()
}

type ui struct {
	pair, stop func()
	forget     func() error
	phones     func() int
	update     func()
	updateText func() string
	hello      string // pemberitahuan kecil saat ikon muncul
}
