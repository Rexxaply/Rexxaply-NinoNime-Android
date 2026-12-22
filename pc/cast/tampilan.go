package cast

import (
	"bytes"
	"embed"
	"log"
	"os"
	"path/filepath"
	"strconv"
)

// Tampilan pemutar: skrip mpv (tampilan/pemutar.lua + ikon.lua) dan huruf Plus Jakarta Sans, ikut di dalam .exe.
//
//go:embed tampilan
var lookFiles embed.FS

// look menulis ulang tampilan supaya selalu sama dengan versi aplikasi, lalu mengembalikan opsi mpv-nya.
// Gagal = video tetap diputar dengan tampilan bawaan mpv.
func (p *Player) look() []string {
	p.themed.Store(false)
	plain := []string{"--script-opts=osc-idlescreen=no,osc-minmousemove=2"}
	if p.ScriptDir == "" {
		return plain
	}
	fonts := filepath.Join(p.ScriptDir, "huruf")
	script := filepath.Join(p.ScriptDir, "pemutar.lua")
	err := os.MkdirAll(fonts, 0o700)
	read := func(name string) []byte {
		b, e := lookFiles.ReadFile("tampilan/" + name)
		if err == nil {
			err = e
		}
		return b
	}
	write := func(path string, b []byte) {
		if old, e := os.ReadFile(path); err == nil && (e != nil || !bytes.Equal(old, b)) {
			err = os.WriteFile(path, b, 0o600)
		}
	}
	write(script, bytes.Join([][]byte{[]byte("local A = (function()\n"), read("ikon.lua"), []byte("end)()\n"), read("pemutar.lua")}, nil))
	for _, n := range []string{"PlusJakartaSans-Regular.ttf", "PlusJakartaSans-Bold.ttf", "OFL.txt"} {
		write(filepath.Join(fonts, n), read("huruf/"+n))
	}
	if err != nil {
		log.Print("tampilan NinoNime tidak terpasang: ", err)
		return plain
	}
	p.themed.Store(true)
	return []string{"--script=" + script, "--osc=no", "--osd-level=0", "--osd-bar=no", "--osd-font=Plus Jakarta Sans", "--osd-fonts-dir=" + fonts}
}

// say menampilkan pesan pendek di atas video.
func (p *Player) say(c *ipc, text string, ms int) {
	if p.themed.Load() {
		_, _ = c.cmd("script-message", "pesan", text, strconv.Itoa(ms))
	} else {
		_, _ = c.cmd("show-text", text, ms)
	}
}
