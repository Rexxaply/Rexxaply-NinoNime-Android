package cast

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

// Dua hal diuji: sejak jendela muncul kursor tidak tertinggal di atas video, dan geseran satu titik memang membuat mpv
// menampilkan lalu menyembunyikan kursor sendiri tanpa memindahkannya.
func TestCursorHides(t *testing.T) {
	bin := os.Getenv("NINO_MPV")
	if bin == "" {
		t.Skip("NINO_MPV tidak diisi")
	}
	srv := httptest.NewTLSServer(http.FileServer(http.Dir("testdata")))
	defer srv.Close()
	app, c := newApp(t, bin)
	app.Player.ExtraArgs = []string{"--ao=null", "--tls-verify=no", "--loop-file=inf"}
	if err := c.Pair(app.Store.NewCode(), "HP"); err != nil {
		t.Fatal(err)
	}
	play := func(noNudge bool) uintptr {
		t.Helper()
		app.Player.noNudge = noNudge
		setCursorPos.Call(300, 300) // diam sebelum jendela muncul, seperti saat Cast dari HP
		time.Sleep(300 * time.Millisecond)
		if err := c.Call("POST", "/v1/play", Payload{V: 1, Title: "Uji kursor", URL: srv.URL + "/seg0.ts"}, nil); err != nil {
			t.Fatal(err)
		}
		wait(t, c, "putar", func(s State) bool { return s.State == "playing" })
		time.Sleep(5 * time.Second)
		var id int64
		raw, err := app.Player.c.cmd("get_property", "window-id")
		if err != nil || json.Unmarshal(raw, &id) != nil {
			t.Fatal("mpv tanpa jendela: ", err)
		}
		return uintptr(id)
	}
	at := [2]int32{300, 300}
	hwnd := play(true)
	_, over := cursorOver(hwnd)
	t.Log("tanpa perbaikan, kursor tertinggal: ", over)
	nudgeCursor(at)
	shown := false
	for i := 0; i < 8 && !shown; i++ {
		time.Sleep(50 * time.Millisecond)
		_, shown = cursorOver(hwnd)
	}
	if !shown {
		t.Error("geseran tidak sampai ke mpv")
	}
	time.Sleep(1700 * time.Millisecond)
	if now, over := cursorOver(hwnd); over || now != at {
		t.Error("kursor tidak sembunyi atau berpindah setelah digeser: ", over, now)
	}
	app.Player.Stop()

	if now, over := cursorOver(play(false)); over || now != at {
		t.Error("kursor masih terlihat di atas video atau berpindah: ", over, now)
	}
}
