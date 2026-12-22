package cast

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"runtime"
	"testing"
	"time"
)

// Tombol kunci diuji dengan klik sungguhan di mpv: terkunci = tanpa bilah judul dan layar penuh dibatalkan, juga setelah ganti video.
func TestWindowLock(t *testing.T) {
	bin := os.Getenv("NINO_MPV")
	if bin == "" || runtime.GOOS != "windows" && os.Getenv("DISPLAY") == "" {
		t.Skip("butuh NINO_MPV dan layar")
	}
	srv := httptest.NewTLSServer(http.FileServer(http.Dir("testdata")))
	defer srv.Close()
	app, c := newApp(t, bin)
	p := app.Player
	p.noNudge = true
	p.ScriptDir = t.TempDir()
	p.ExtraArgs = []string{"--ao=null", "--tls-verify=no", "--loop-file=inf", "--geometry=640x360+100+100"}
	defer p.Stop()
	if err := c.Pair(app.Store.NewCode(), "HP"); err != nil {
		t.Fatal(err)
	}
	play := func(file string) {
		t.Helper()
		if err := c.Call("POST", "/v1/play", Payload{V: 1, Title: "Uji kunci", URL: srv.URL + "/" + file}, nil); err != nil {
			t.Fatal(err)
		}
		wait(t, c, "putar", func(s State) bool { return s.State == "playing" })
	}
	get := func(name string, v any) bool {
		raw, err := p.c.cmd("get_property", name)
		return err == nil && json.Unmarshal(raw, v) == nil
	}
	do := func(a ...any) {
		t.Helper()
		if _, err := p.c.cmd(a...); err != nil {
			t.Fatal(a, err)
		}
	}
	// is menunggu sampai semua properti bernilai seperti yang diminta, lalu memastikan tetap begitu
	is := func(what string, want map[string]bool) {
		t.Helper()
		ok := 0
		var last map[string]bool
		for i := 0; i < 100 && ok < 6; i++ {
			last = map[string]bool{}
			same := true
			for k, w := range want {
				var b bool
				get(k, &b)
				last[k] = b
				same = same && b == w
			}
			if ok++; !same {
				ok = 0
			}
			time.Sleep(50 * time.Millisecond)
		}
		if ok < 6 {
			t.Fatalf("%s: %v, seharusnya %v", what, last, want)
		}
	}
	const flag = "user-data/ninonime/terkunci"
	open := map[string]bool{"border": true, "fullscreen": false, flag: false}
	locked := map[string]bool{"border": false, "fullscreen": false, "window-maximized": false, flag: true}
	// click mengeklik pojok kanan atas, tempat gemboknya
	click := func() {
		t.Helper()
		var w, h, scale float64 = 0, 0, 1
		get("osd-width", &w)
		get("osd-height", &h)
		get("display-hidpi-scale", &scale)
		s := min(44*scale, w/4, h/4)
		do("mouse", int(w/2), int(h/2))
		time.Sleep(150 * time.Millisecond)
		do("mouse", int(w-0.8*s), int(0.8*s))
		time.Sleep(150 * time.Millisecond)
		do("keydown", "MBTN_LEFT") // keypress tidak terbaca sebagai tekan lalu lepas
		time.Sleep(60 * time.Millisecond)
		do("keyup", "MBTN_LEFT")
		time.Sleep(400 * time.Millisecond) // jangan terbaca klik ganda oleh klik berikutnya
	}

	play("seg0.ts")
	click() // layar penuh: tombolnya tidak ada
	is("klik di layar penuh", map[string]bool{"fullscreen": true, "border": true, flag: false})
	do("set_property", "fullscreen", false)
	is("jendela", open)
	time.Sleep(500 * time.Millisecond)
	click()
	is("dikunci", locked)
	do("keypress", "f")
	is("tombol F", locked)
	do("keypress", "MBTN_LEFT_DBL")
	is("klik ganda", locked)
	do("set_property", "fullscreen", true)
	is("layar penuh dipaksa", locked)
	play("seg1.ts")
	is("ganti video", locked)
	click()
	is("dibuka", open)
	do("keypress", "f")
	is("layar penuh lagi setelah dibuka", map[string]bool{"fullscreen": true, flag: false})
}
