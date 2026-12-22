package cast

import (
	"os"
	"os/exec"
	"strings"
	"testing"
	"time"
)

func TestCodeScreen(t *testing.T) {
	s := codeScreen(1280, "042917", `LAPTOP{\b1}`, time.Minute, 3*time.Minute, true)
	if !strings.Contains(s, "042 917") || !strings.Contains(s, "}2:00") || strings.Contains(s, `LAPTOP{`) {
		t.Fatal(s)
	}
	if s = codeScreen(1280, "042917", "PC", 3*time.Minute-500*time.Millisecond, 3*time.Minute, false); !strings.Contains(s, "}0:01") || !strings.Contains(s, "Terlalu banyak") {
		t.Fatal(s)
	}
}

func (s *Store) current() string { s.mu.Lock(); defer s.mu.Unlock(); return s.code }

func until(t *testing.T, what string, ok func() bool) {
	t.Helper()
	for end := time.Now().Add(15 * time.Second); time.Now().Before(end); time.Sleep(30 * time.Millisecond) {
		if ok() {
			return
		}
	}
	t.Fatal("menunggu ", what)
}

func TestCodeRotates(t *testing.T) {
	bin := os.Getenv("NINO_MPV")
	if bin == "" {
		var err error
		if bin, err = exec.LookPath("mpv"); err != nil {
			t.Skip("mpv tidak ada")
		}
	}
	app, c := newApp(t, bin)
	app.Store.ttl = 2 * time.Second // sebelum pemasangan dibuka
	if err := app.OpenPairing(); err != nil {
		t.Fatal(err)
	}
	until(t, "kode pertama", func() bool { return app.Store.current() != "" })
	first := app.Store.current()
	until(t, "kode berganti", func() bool { n := app.Store.current(); return n != "" && n != first })
	if c.Pair(first, "HP") == nil {
		t.Fatal("kode lama masih diterima")
	}
	app.Store.mu.Lock()
	app.Store.ttl = time.Minute // giliran berikutnya cukup lama untuk dipasangkan
	app.Store.mu.Unlock()
	old := app.Store.current()
	until(t, "kode panjang", func() bool { n := app.Store.current(); return n != "" && n != old })
	if err := c.Pair(app.Store.current(), "HP"); err != nil {
		t.Fatal(err)
	}
	until(t, "layar kode tertutup", func() bool { return !app.pairing.Load() && app.Store.current() == "" })

	// jendela ditutup pengguna → pemasangan ikut tertutup
	until(t, "mpv keluar", func() bool { app.Player.mu.Lock(); defer app.Player.mu.Unlock(); return app.Player.c == nil })
	if err := app.OpenPairing(); err != nil {
		t.Fatal(err)
	}
	until(t, "kode baru", func() bool { return app.Store.current() != "" })
	app.Player.mu.Lock()
	mp := app.Player.c
	app.Player.mu.Unlock()
	_, _ = mp.cmd("quit")
	until(t, "pemasangan tertutup", func() bool { return !app.pairing.Load() && app.Store.current() == "" })
}
