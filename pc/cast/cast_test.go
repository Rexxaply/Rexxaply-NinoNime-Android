package cast

import (
	"context"
	"encoding/json"
	"net"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"testing"
	"time"
)

func valid() Payload {
	return Payload{V: 1, URL: "https://cdn.example/v.m3u8", Headers: map[string]string{
		"User-Agent": "UA/1 (a, b)", "referer": "https://situs.example/", "Origin": "https://situs.example", "Cookie": "a=1; b=2",
		"X-Extra": "x,y", "Host": "jahat", "Range": "bytes=0-", "Accept-Encoding": "gzip"}}
}

func TestSplitHeaders(t *testing.T) {
	p := valid()
	if err := p.Validate(); err != nil {
		t.Fatal(err)
	}
	h := p.splitHeaders()
	if h.userAgent != "UA/1 (a, b)" || h.referer != "https://situs.example/" {
		t.Fatalf("%+v", h)
	}
	if h.cookies != "a=1; path=/; domain=cdn.example\nb=2; path=/; domain=cdn.example\n" {
		t.Fatalf("cookie %q", h.cookies)
	}
	if ck := cookiesFor("https://cdn.example:8443/v", "a=1"); ck != "a=1; path=/; domain=cdn.example\na=1; path=/; domain=cdn.example:8443\n" {
		t.Fatalf("cookie port %q", ck)
	}
	all := strings.Join(h.fields, "|")
	if len(h.fields) != 2 || !strings.Contains(all, "Origin: https://situs.example") || !strings.Contains(all, "X-Extra: x,y") {
		t.Fatalf("fields %q", h.fields)
	}
}

func TestValidateRejects(t *testing.T) {
	for name, f := range map[string]func(*Payload){
		"versi":         func(p *Payload) { p.V = 2 },
		"file":          func(p *Payload) { p.URL = "file:///C:/Windows/win.ini" },
		"edl":           func(p *Payload) { p.URL = "edl://x" },
		"tanpa host":    func(p *Payload) { p.URL = "https:///x" },
		"baris baru":    func(p *Payload) { p.URL = "https://a/\nb" },
		"sisip header":  func(p *Payload) { p.Headers["Referer"] = "x\r\nCookie: y" },
		"nama header":   func(p *Payload) { p.Headers["A B"] = "x" },
		"subtitle file": func(p *Payload) { p.Subtitles = []Subtitle{{URL: "file:///etc/passwd"}} },
	} {
		p := valid()
		f(&p)
		if p.Validate() == nil {
			t.Errorf("%s: seharusnya ditolak", name)
		}
	}
}

// Contoh yang sama diuji di sisi HP (jvm-tests/CastPayloadTest.kt).
func TestPhonePayload(t *testing.T) {
	raw, err := os.ReadFile("testdata/payload.json")
	if err != nil {
		t.Fatal(err)
	}
	var p Payload
	if err := json.Unmarshal(raw, &p); err != nil {
		t.Fatal(err)
	}
	if err := p.Validate(); err != nil {
		t.Fatal(err)
	}
	h := p.splitHeaders()
	if p.StartMs != 65000 || p.Speed != 1.5 || !p.Subtitles[0].Default || h.userAgent != "UA HP" || h.referer != "https://situs.example/nonton" ||
		!strings.Contains(h.cookies, "sesi=1; path=/; domain=cdn.example:8443") || len(h.fields) != 2 {
		t.Fatalf("%+v %+v", p, h)
	}
}

func TestDoH(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("name") != "cdn.example" {
			w.WriteHeader(400)
		}
		_, _ = w.Write([]byte(`{"Status":0,"Answer":[{"name":"cdn.example","type":5,"TTL":30,"data":"x.example."},{"name":"x.example","type":1,"TTL":120,"data":"203.0.113.9"}]}`))
	}))
	defer srv.Close()
	// satu server mati & satu lambat tidak boleh menahan jawaban
	slow := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { time.Sleep(1500 * time.Millisecond) }))
	defer slow.Close()
	start := time.Now()
	np := &NetProxy{doh: srv.Client(), servers: []string{"http://127.0.0.1:1", slow.URL, srv.URL}}
	if ips, _ := np.race(context.Background(), "cdn.example"); len(ips) != 1 || time.Since(start) > time.Second {
		t.Fatal(ips, time.Since(start))
	}
	ips, ttl, err := (&NetProxy{doh: srv.Client()}).dohQuery(context.Background(), srv.URL, "cdn.example")
	if err != nil || len(ips) != 1 || ips[0] != "203.0.113.9" || ttl != 2*time.Minute {
		t.Fatal(ips, ttl, err)
	}
}

func TestLocalIP(t *testing.T) {
	for ip, want := range map[string]bool{"192.168.1.1": true, "127.0.0.1": true, "10.0.0.1": true, "169.254.1.1": true, "::1": true, "1.1.1.1": false, "8.8.8.8": false} {
		if isLocalIP(net.ParseIP(ip)) != want {
			t.Error(ip)
		}
	}
}

func newApp(t *testing.T, bin string) (*App, *Client) {
	t.Helper()
	st, err := OpenStore(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	px, err := StartNetProxy(true)
	if err != nil {
		t.Fatal(err)
	}
	var lm sync.Mutex
	var logs []string
	app := &App{Store: st, Name: "PC Uji", Player: &Player{Bin: bin, ProxyAddr: px.Addr, LogLevel: "v",
		ExtraArgs: []string{"--vo=null", "--ao=null", "--tls-verify=no"}, // server uji bersertifikat buatan sendiri
		Log:       func(s string) { lm.Lock(); logs = append(logs, s); lm.Unlock() }}}
	t.Cleanup(func() {
		if t.Failed() {
			lm.Lock()
			t.Log("log mpv:\n" + strings.Join(logs[max(0, len(logs)-150):], "\n"))
			lm.Unlock()
		}
	})
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	udp, err := net.ListenPacket("udp4", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	ctx, cancel := context.WithCancel(context.Background())
	done := make(chan struct{})
	go func() { _ = app.Serve(ctx, ln, udp); close(done) }()
	t.Cleanup(func() { cancel(); <-done; app.Player.Stop(); px.Close() })
	l, err := Discover(udp.LocalAddr().String(), 300*time.Millisecond)
	if err != nil || len(l) != 1 || l[0].Name != "PC Uji" || l[0].ID != st.Fingerprint()[:16] {
		t.Fatalf("penemuan: %v %v", l, err)
	}
	return app, &Client{Addr: ln.Addr().String()}
}

func TestPairing(t *testing.T) {
	app, c := newApp(t, "tidak-ada")
	if err := c.Pair("123456", "HP"); err == nil {
		t.Fatal("tanpa pemasangan terbuka harus ditolak")
	}
	code := app.Store.NewCode()
	bad := "000000"
	if code == bad {
		bad = "111111"
	}
	for i := 0; i < codeAttempts; i++ {
		if c.Pair(bad, "HP") == nil {
			t.Fatal("kode salah diterima")
		}
	}
	if c.Pair(code, "HP") == nil {
		t.Fatal("kode harus hangus setelah terlalu banyak percobaan")
	}
	code = app.Store.NewCode()
	if err := c.Pair(code, "HP"); err != nil {
		t.Fatal(err)
	}
	if (&Client{Addr: c.Addr}).Pair(code, "HP2") == nil {
		t.Fatal("kode hanya boleh dipakai sekali")
	}
	if err := c.Call("GET", "/v1/status", nil, nil); err != nil {
		t.Fatal(err)
	}
	if (&Client{Addr: c.Addr, Token: "salah"}).Call("GET", "/v1/status", nil, nil) == nil {
		t.Fatal("token salah diterima")
	}
	if (&Client{Addr: c.Addr, Token: c.Token, Fingerprint: strings.Repeat("0", 64)}).Call("GET", "/v1/status", nil, nil) == nil {
		t.Fatal("sertifikat lain diterima")
	}
	again, err := OpenStore(filepath.Dir(app.Store.path)) // aplikasi dibuka ulang: HP tetap dikenal
	if err != nil || !again.Allowed(c.Token) || again.Fingerprint() != c.Fingerprint {
		t.Fatal("pemasangan tidak tersimpan")
	}
	raw, _ := os.ReadFile(app.Store.path)
	if strings.Contains(string(raw), c.Token) {
		t.Fatal("token asli tidak boleh tersimpan di PC")
	}
	if err := c.Call("DELETE", "/v1/pair", nil, nil); err != nil {
		t.Fatal(err)
	}
	if c.Call("GET", "/v1/status", nil, nil) == nil {
		t.Fatal("HP yang dilepas masih diterima")
	}
}

func TestCodeExpires(t *testing.T) {
	s, err := OpenStore(t.TempDir())
	if err != nil {
		t.Fatal(err)
	}
	code := s.NewCode()
	s.now = func() time.Time { return time.Now().Add(codeTTL + time.Second) }
	n := strings.Repeat("a", 32)
	if _, _, err := s.Pair("HP", n, Proof(PairKey(code, s.fp, n), "hp")); err != errClosed {
		t.Fatal(err)
	}
}

func TestProxyRejectsLocal(t *testing.T) {
	px, err := StartNetProxy(false)
	if err != nil {
		t.Fatal(err)
	}
	defer px.Close()
	srv := httptest.NewServer(http.NotFoundHandler())
	defer srv.Close()
	pu, _ := url.Parse("http://" + px.Addr)
	hc := http.Client{Transport: &http.Transport{Proxy: func(*http.Request) (*url.URL, error) { return pu, nil }}}
	res, err := hc.Get(srv.URL)
	if err != nil || res.StatusCode != http.StatusBadGateway {
		t.Fatal(res, err)
	}
}

// Server HTTPS sungguhan dengan pemeriksaan sertifikat dan DoH aktif, persis pemakaian nyata (hanya di CI: NINO_NET=1).
func TestRealHTTPS(t *testing.T) {
	bin := os.Getenv("NINO_MPV")
	if bin == "" || os.Getenv("NINO_NET") == "" {
		t.Skip("NINO_NET tidak diisi")
	}
	app, c := newApp(t, bin)
	app.Player.ExtraArgs = []string{"--vo=null", "--ao=null"}
	if err := c.Pair(app.Store.NewCode(), "HP"); err != nil {
		t.Fatal(err)
	}
	var s State
	for _, u := range []string{"https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_4x3/bipbop_4x3_variant.m3u8"} {
		if err := c.Call("POST", "/v1/play", Payload{V: 1, URL: u, Headers: map[string]string{"User-Agent": tUA}}, nil); err != nil {
			t.Fatal(err)
		}
		if s = wait(t, c, "putar", func(s State) bool { return s.State == "error" || s.PosMs > 500 }); s.State != "error" {
			return
		}
	}
	t.Fatalf("%+v", s)
}

// ---- uji ujung ke ujung dengan mpv sungguhan (NINO_MPV atau mpv di PATH)

type seen struct {
	mu  sync.Mutex
	req []*http.Request
}

func (s *seen) add(r *http.Request) { s.mu.Lock(); s.req = append(s.req, r); s.mu.Unlock() }

func (s *seen) list() []*http.Request {
	s.mu.Lock()
	defer s.mu.Unlock()
	return append([]*http.Request{}, s.req...)
}

const (
	tUA  = "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0"
	tRef = "https://situs.example/nonton?a=1,2"
	tOri = "https://situs.example"
)

func strict(files string, s *seen, needCookie bool) http.Handler {
	fs := http.FileServer(http.Dir(files))
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		s.add(r)
		if r.Header.Get("Referer") != tRef || r.Header.Get("Origin") != tOri || r.Header.Get("User-Agent") != tUA ||
			needCookie && r.Header.Get("Cookie") == "" {
			w.WriteHeader(http.StatusForbidden)
			return
		}
		fs.ServeHTTP(w, r)
	})
}

func wait(t *testing.T, c *Client, what string, ok func(State) bool) State {
	t.Helper()
	var s State
	for end := time.Now().Add(25 * time.Second); time.Now().Before(end); time.Sleep(100 * time.Millisecond) {
		if err := c.Call("GET", "/v1/status", nil, &s); err != nil {
			t.Fatal(err)
		}
		if ok(s) {
			return s
		}
	}
	t.Fatalf("menunggu %s, terakhir %+v", what, s)
	return s
}

func TestTrace(t *testing.T) {
	srv := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { _, _ = w.Write(make([]byte, 5000)) }))
	defer srv.Close()
	px, err := StartNetProxy(true)
	if err != nil {
		t.Fatal(err)
	}
	defer px.Close()
	begin := time.Now()
	u, _ := url.Parse("http://" + px.Addr)
	tr := srv.Client().Transport.(*http.Transport).Clone()
	tr.Proxy = http.ProxyURL(u)
	res, err := (&http.Client{Transport: tr}).Get(srv.URL + "/film.mp4?token=rahasia")
	if err != nil {
		t.Fatal(err)
	}
	res.Body.Close()
	s := px.Trace(begin)
	if !strings.HasPrefix(s, "1 sambungan [+") || !strings.Contains(s, srv.Listener.Addr().String()) || strings.Contains(s, "jawab 0") || strings.Contains(s, "rahasia") {
		t.Fatal(s)
	}
	if s = px.Trace(time.Now()); s != "0 sambungan " {
		t.Fatal(s)
	}
}

func TestCastEndToEnd(t *testing.T) {
	bin := os.Getenv("NINO_MPV")
	if bin == "" {
		var err error
		if bin, err = exec.LookPath("mpv"); err != nil {
			t.Skip("mpv tidak ada")
		}
	}
	const media = "testdata" // seg0.ts..seg4.ts, 20 detik
	// master di "localhost", segmen di "127.0.0.1": dua host berbeda seperti situs dan CDN-nya; segmen disamarkan .jpg
	var master, seg seen
	dir := t.TempDir()
	segs := httptest.NewTLSServer(strict(dir, &seg, false))
	defer segs.Close()
	_, segPort, _ := net.SplitHostPort(segs.Listener.Addr().String())
	pl := "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:5\n#EXT-X-MEDIA-SEQUENCE:0\n"
	names, _ := filepath.Glob(filepath.Join(media, "seg*.ts"))
	for i := range names {
		n := "seg" + string(rune('0'+i))
		raw, err := os.ReadFile(filepath.Join(media, n+".ts"))
		if err != nil {
			t.Fatal(err)
		}
		_ = os.WriteFile(filepath.Join(dir, n+".jpg"), raw, 0o600)
		pl += "#EXTINF:4.0,\nhttps://127.0.0.1:" + segPort + "/" + n + ".jpg\n"
	}
	_ = os.WriteFile(filepath.Join(dir, "main.m3u8"), []byte(pl+"#EXT-X-ENDLIST\n"), 0o600)
	_ = os.WriteFile(filepath.Join(dir, "id.vtt"), []byte("WEBVTT\n\n00:00.000 --> 00:15.000\nHalo\n"), 0o600)
	top := httptest.NewTLSServer(strict(dir, &master, true))
	defer top.Close()
	_, topPort, _ := net.SplitHostPort(top.Listener.Addr().String())
	base := "https://localhost:" + topPort

	app, c := newApp(t, bin)
	if err := c.Pair(app.Store.NewCode(), "HP"); err != nil {
		t.Fatal(err)
	}
	p := Payload{V: 1, Title: "Judul · Ep 1", URL: base + "/main.m3u8", StartMs: 6000,
		Headers:   map[string]string{"User-Agent": tUA, "Referer": tRef, "Origin": tOri, "Cookie": "sesi=rahasia; b=2"},
		Subtitles: []Subtitle{{URL: base + "/id.vtt", Label: "Indonesia", Lang: "id", Default: true}, {URL: base + "/tidak-ada.vtt", Label: "Rusak"}}}
	if err := c.Call("POST", "/v1/play", p, nil); err != nil {
		t.Fatal(err)
	}
	s := wait(t, c, "putar", func(s State) bool {
		return s.State == "error" || s.State == "playing" && s.PosMs > 6500 && len(s.Subs) > 0
	})
	if time.Now().Unix()-s.CastID > 60 {
		t.Error("cast_id harus unik antar pembukaan aplikasi: ", s.CastID)
	}
	if s.State != "playing" || s.PosMs > 14000 || s.Subs[0].Label != "Indonesia" || !s.Subs[0].Selected {
		for _, r := range append(master.list(), seg.list()...) {
			t.Log(r.Host, r.URL, r.Header)
		}
		t.Fatalf("%+v", s)
	}
	if len(master.list()) == 0 || len(seg.list()) == 0 {
		t.Fatal("server tidak menerima permintaan")
	}
	for _, r := range master.list() {
		if ck := r.Header.Get("Cookie"); !strings.Contains(ck, "sesi=rahasia") || !strings.Contains(ck, "b=2") {
			t.Errorf("cookie tidak sampai ke host asal: %s %q", r.URL, ck)
		}
	}
	for _, r := range seg.list() {
		if r.Header.Get("Cookie") != "" {
			t.Errorf("cookie bocor ke host lain: %s", r.URL)
		}
	}
	do := func(a string, v float64) {
		t.Helper()
		if err := c.Call("POST", "/v1/control", map[string]any{"action": a, "value": v}, nil); err != nil {
			t.Fatal(a, err)
		}
	}
	do("pause", 0)
	wait(t, c, "jeda", func(s State) bool { return s.State == "paused" })
	do("seek", 2000)
	do("volume", 40)
	wait(t, c, "geser", func(s State) bool { return s.PosMs >= 1500 && s.PosMs < 3500 && s.Volume == 40 })
	do("sub", 0)
	wait(t, c, "subtitle mati", func(s State) bool { return !s.Subs[0].Selected })
	do("resume", 0)
	do("seek", 18500)
	wait(t, c, "selesai", func(s State) bool { return s.State == "ended" })

	// tanpa Referer yang benar server menolak, dan HP harus diberi tahu kodenya; header video lama tidak boleh terbawa
	q := p
	q.Headers = map[string]string{"User-Agent": tUA}
	if err := c.Call("POST", "/v1/play", q, nil); err != nil {
		t.Fatal(err)
	}
	s = wait(t, c, "ditolak", func(s State) bool { return s.State == "error" || s.State == "playing" })
	if s.State != "error" || s.HTTP != 403 {
		t.Fatalf("%+v", s)
	}
	reqs := master.list()
	if l := reqs[len(reqs)-1]; l.Header.Get("Referer") != "" || l.Header.Get("Cookie") != "" || l.Header.Get("Origin") != "" {
		t.Fatalf("header lama terbawa: %v", l.Header)
	}

	// HLS yang alamatnya tidak berakhiran .m3u8 tetap satu video utuh, dan subtitlenya tetap termuat
	_ = os.WriteFile(filepath.Join(dir, "daftar.txt"), []byte(pl+"#EXT-X-ENDLIST\n"), 0o600)
	o := p
	o.URL, o.HLS = base+"/daftar.txt", true
	if err := c.Call("POST", "/v1/play", o, nil); err != nil {
		t.Fatal(err)
	}
	s = wait(t, c, "hls tanpa .m3u8", func(s State) bool {
		return s.State == "error" || s.State == "ended" || s.State == "playing" && s.PosMs > 6500 && len(s.Subs) > 0
	})
	if s.State != "playing" || s.DurMs < 15000 || !s.Subs[0].Selected {
		t.Fatalf("hls tanpa .m3u8: %+v", s)
	}

	// playlist jahat tidak boleh membuka berkas di PC
	secret := filepath.Join(dir, "seg0.jpg")
	_ = os.WriteFile(filepath.Join(dir, "jahat.m3u8"), []byte("#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4,\nfile://"+filepath.ToSlash(secret)+"\n#EXT-X-ENDLIST\n"), 0o600)
	q = p
	q.URL, q.StartMs, q.Subtitles = base+"/jahat.m3u8", 0, nil
	if err := c.Call("POST", "/v1/play", q, nil); err != nil {
		t.Fatal(err)
	}
	if s = wait(t, c, "berkas lokal ditolak", func(s State) bool { return s.State != "loading" }); s.State != "error" && s.State != "ended" || s.PosMs > 0 {
		t.Fatalf("berkas lokal terbuka: %+v", s)
	}

	// putar lagi lalu jendela ditutup dari PC → "closed" dengan posisi terakhir
	if err := c.Call("POST", "/v1/play", p, nil); err != nil {
		t.Fatal(err)
	}
	wait(t, c, "putar lagi", func(s State) bool { return s.State == "playing" && s.PosMs > 6500 })
	app.Player.mu.Lock()
	mp := app.Player.c
	app.Player.mu.Unlock()
	_, _ = mp.cmd("quit")
	if s = wait(t, c, "ditutup", func(s State) bool { return s.State == "closed" }); s.PosMs < 6000 {
		t.Fatalf("%+v", s)
	}
	if err := c.Call("POST", "/v1/play", p, nil); err != nil {
		t.Fatal(err)
	}
	wait(t, c, "putar setelah ditutup", func(s State) bool { return s.State == "playing" && s.PosMs > 6500 })
	var last State
	if err := c.Call("POST", "/v1/control", map[string]any{"action": "stop"}, &last); err != nil || last.PosMs < 6000 {
		t.Fatal(last, err)
	}
	wait(t, c, "berhenti", func(s State) bool { return s.State == "idle" })
	_ = json.NewEncoder(os.Stderr).Encode(last)
}
