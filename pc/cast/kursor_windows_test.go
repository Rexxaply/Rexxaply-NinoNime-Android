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
	setCursorPos.Call(300, 300)
	user32.NewProc("mouse_event").Call(1, 3, 0, 0, 0) // kursor baru digambar Windows setelah mouse pernah bergerak
	time.Sleep(300 * time.Millisecond)
	now, drawn := cursorState()
	t.Log("kursor digambar di layar ini: ", drawn, now)
	hwnd := play(true)
	_, left := cursorOver(hwnd)
	t.Log("tanpa geseran, kursor tertinggal: ", left)
	if !inFront(hwnd) {
		t.Error("video tidak di depan")
	}
	// mpv sendiri yang ditanya apakah mouse sampai kepadanya; sekali lagi setelah cadangan Alt (mode menu harus batal)
	reach := func(how string) {
		t.Helper()
		for _, x := range []int{301, 300} {
			setCursorPos.Call(uintptr(x), 300)
			var pos struct {
				X, Y  int
				Hover bool
			}
			for i := 0; i < 40 && pos.X != x; i++ {
				time.Sleep(25 * time.Millisecond)
				raw, err := app.Player.c.cmd("get_property", "mouse-pos")
				if err != nil || json.Unmarshal(raw, &pos) != nil {
					t.Fatal("mouse-pos: ", err)
				}
			}
			t.Logf("mouse menurut mpv: %+v", pos)
			if pos.X != x || !pos.Hover {
				t.Error("mouse tidak sampai ke mpv: ", how)
			}
		}
	}
	reach("biasa")
	altFocus(hwnd)
	time.Sleep(200 * time.Millisecond)
	reach("sesudah Alt")
	time.Sleep(1700 * time.Millisecond)
	nudgeCursor(at)
	shown := false
	for i := 0; i < 8 && !shown; i++ {
		time.Sleep(50 * time.Millisecond)
		_, shown = cursorOver(hwnd)
	}
	if drawn && !shown {
		t.Error("kursor tidak terbaca terlihat setelah digeser")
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
