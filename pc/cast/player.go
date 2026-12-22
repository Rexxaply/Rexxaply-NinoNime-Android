package cast

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"os/exec"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// State pemutaran yang dibaca HP lewat /v1/status.
type State struct {
	State  string  `json:"state"` // idle · loading · playing · paused · buffering · ended · error · closed
	CastID int64   `json:"cast_id"`
	Title  string  `json:"title"`
	PosMs  int64   `json:"pos_ms"`
	DurMs  int64   `json:"dur_ms"`
	Volume int     `json:"volume"`
	Speed  float64 `json:"speed"`
	Subs   []Track `json:"subs"`
	Audios []Track `json:"audios"`
	Muted  bool    `json:"muted"`
	Full   bool    `json:"fullscreen"`
	Locked bool    `json:"locked"` // kunci jendela, lihat tampilan/pemutar.lua
	Pinned bool    `json:"pinned"` // jendela selalu di atas aplikasi lain
	Ask    int     `json:"ask"`    // kode episode yang dipilih di PC, 0 = tidak ada; HP yang mencari dan mengirim videonya
	Error  string  `json:"error,omitempty"`
	HTTP   int     `json:"http,omitempty"` // kode balasan server video, mis. 403
}

type Track struct {
	ID       int64  `json:"id"`
	Label    string `json:"label"`
	Selected bool   `json:"selected"`
}

// Player mengendalikan satu proses mpv; dijalankan saat dibutuhkan dan ditutup setelah selesai.
type Player struct {
	Bin       string
	ProxyAddr string
	ExtraArgs []string // hanya untuk uji
	LogLevel  string   // tingkat log mpv; kosong = warn
	Log       func(string)
	IdleQuit  time.Duration
	AskWait   time.Duration          // hanya untuk uji
	CacheDir  string                 // shader kartu grafis disimpan di sini supaya mpv tidak menyusunnya ulang tiap dibuka
	ScriptDir string                 // tampilan NinoNime ditulis ke sini tiap pemutar dibuka; kosong = tampilan bawaan mpv
	Warm      func(string)           // dipanggil dengan alamat video sebelum pemutar siap
	Trace     func(time.Time) string // ringkasan sambungan sejak waktu itu, dicatat kalau videonya lama mulai

	op   sync.Mutex // satu operasi putar/tutup pada satu waktu
	draw sync.Mutex // layar kode

	mu       sync.Mutex
	c        *ipc
	proc     *exec.Cmd
	gone     chan struct{} // tertutup saat proses mpv sudah keluar
	st       State
	entry    int64 // id entri mpv yang sedang aktif; kejadian milik entri lama diabaikan
	loaded   bool
	started  bool // gambar pertama sudah tampil
	begin    time.Time
	opened   time.Duration // lama membuka berkas, untuk catatan mulai lambat
	paused   bool
	cacheing bool
	eps      []Episode
	pend     *Payload // subtitle dipasang setelah video terbuka
	idle     *time.Timer
	codeOn   bool
	noNudge  bool        // hanya untuk uji
	themed   atomic.Bool // tampilan NinoNime terpasang di mpv yang sedang berjalan
}

const (
	slowStart = 4 * time.Second
	askWait   = 30 * time.Second // HP mencari server episodenya dulu; sumber yang lambat butuh belasan detik
	lockProp  = "user-data/ninonime/terkunci"
	pinProp   = "user-data/ninonime/disematkan"
	epProp    = "user-data/ninonime/episode"
)

var (
	httpErr  = regexp.MustCompile(`(?i)HTTP error (\d{3})`)
	urlQuery = regexp.MustCompile(`(https?://[^\s?'"]+)\?[^\s'"]*`)
)

func (p *Player) args(pipe string) []string {
	a := []string{
		"--no-config", "--idle=yes", "--force-window=yes", "--fullscreen", "--ontop", "--keep-open=no", "--title=NinoNime PC",
		"--input-ipc-server=" + pipe, "--ytdl=no", "--load-scripts=no", "--no-terminal", "--save-position-on-quit=no",
		"--hwdec=auto-safe", "--cache=yes", "--demuxer-max-bytes=150MiB", "--network-timeout=30", "--sub-auto=no", "--audio-file-auto=no",
		// CDN sering menyamarkan segmen sebagai .jpg/.html; berkas lokal tetap dilarang lewat daftar protokol
		"--demuxer-lavf-o=allowed_extensions=ALL,extension_picky=0,protocol_whitelist=[http,https,tls,tcp,crypto,data,httpproxy]",
	}
	if p.ProxyAddr != "" {
		a = append(a, "--http-proxy=http://"+p.ProxyAddr)
	}
	if p.CacheDir != "" {
		a = append(a, "--gpu-shader-cache-dir="+p.CacheDir)
	}
	a = append(a, p.look()...)
	return append(a, p.ExtraArgs...)
}

func (p *Player) ensure() (*ipc, error) {
	p.mu.Lock()
	c := p.c
	p.stopIdle()
	p.mu.Unlock()
	if c != nil {
		return c, nil
	}
	id := make([]byte, 12)
	if _, err := rand.Read(id); err != nil {
		return nil, err
	}
	pipe := pipeName(hex.EncodeToString(id))
	cmd := exec.Command(p.Bin, p.args(pipe)...)
	hideConsole(cmd)
	if err := cmd.Start(); err != nil {
		return nil, fmt.Errorf("mpv tidak bisa dijalankan: %w", err)
	}
	gone := make(chan struct{})
	go func() { _ = cmd.Wait(); close(gone); p.exited(cmd) }()
	for end := time.Now().Add(15 * time.Second); ; {
		rw, err := dialPipe(pipe)
		if err == nil {
			c = newIPC(rw, p.event)
			break
		}
		select {
		case <-gone:
			return nil, errors.New("mpv tertutup saat dibuka")
		case <-time.After(50 * time.Millisecond):
		}
		if time.Now().After(end) {
			_ = cmd.Process.Kill()
			return nil, errIPC
		}
	}
	p.mu.Lock()
	p.c, p.proc, p.gone = c, cmd, gone
	p.mu.Unlock()
	for i, name := range []string{"time-pos", "duration", "pause", "paused-for-cache", "volume", "speed", "track-list", "mute", "fullscreen", lockProp, pinProp} {
		if _, err := c.cmd("observe_property", i+1, name); err != nil {
			p.quit()
			return nil, err
		}
	}
	// mpv 0.42+ memakai libcurl yang mengabaikan stream-lavf-o (cookie terikat host). Kembali ke HTTP ffmpeg; mpv lama tidak
	// mengenal opsi ini, jadi galatnya diabaikan (kalau gagal di mpv baru, uji cookie yang menangkapnya).
	_, _ = c.cmd("set_property", "curl-enabled", false)
	level := p.LogLevel
	if level == "" {
		level = "warn"
	}
	_, _ = c.cmd("request_log_messages", level) // dari sini kode HTTP penolakan server terbaca
	return c, nil
}

// Play memuat video baru (menggantikan yang sedang diputar). p.Validate harus sudah lolos.
func (p *Player) Play(v Payload) (int64, error) {
	p.op.Lock()
	defer p.op.Unlock()
	begin := time.Now()
	if p.Warm != nil {
		p.Warm(v.URL)
	}
	c, err := p.ensure()
	if err != nil {
		return 0, err
	}
	h := v.splitHeaders()
	p.mu.Lock()
	p.entry, p.loaded, p.started, p.begin, p.paused, p.cacheing, p.pend, p.eps = -1, false, false, begin, false, false, &v, nil
	castID := p.st.CastID + 1
	if castID == 1 {
		castID = time.Now().Unix() // tetap unik setelah aplikasi dibuka ulang: HP memakainya untuk mengenali sesi yang disimpannya
	}
	p.st = State{State: "loading", CastID: castID, Title: v.Title, PosMs: v.StartMs, Volume: p.st.Volume, Speed: v.Speed, Subs: []Track{}, Audios: []Track{}, Muted: p.st.Muted, Full: p.st.Full, Locked: p.st.Locked, Pinned: p.st.Pinned}
	p.mu.Unlock()
	p.hideCode(c)
	go p.showLoading(c, castID, v.Title)
	if !p.noNudge {
		go p.quietCursor(c, castID)
	}
	_, _ = c.cmd("set_property", epProp, map[string]any{"now": 0, "items": []Episode{}}) // daftar barunya menyusul dari HP
	_, _ = c.cmd("script-message", "pesan", "", "0")                                     // "Menyiapkan episode …" sudah selesai
	log.Printf("putar: pemutar siap dalam %s", time.Since(begin).Round(time.Millisecond))

	avopts := map[string]string{}
	if h.cookies != "" {
		avopts["cookies"] = h.cookies
	}
	if h.fields == nil {
		h.fields = []string{}
	}
	// semua diisi ulang tiap video (termasuk nilai kosong) supaya header judul sebelumnya tidak terbawa
	for _, kv := range []struct {
		k string
		v any
	}{
		{"user-agent", h.userAgent}, {"referrer", h.referer}, {"http-header-fields", h.fields}, {"stream-lavf-o", avopts},
		{"start", strconv.FormatFloat(float64(v.StartMs)/1000, 'f', 3, 64)}, {"force-media-title", v.Title},
		{"speed", v.Speed}, {"pause", false}, {"sid", "auto"}, {"sub-visibility", !v.SubOff},
	} {
		if _, err := c.cmd("set_property", kv.k, kv.v); err != nil {
			p.fail("Pemutar PC tidak siap.")
			return 0, fmt.Errorf("%s: %w", kv.k, err)
		}
	}
	load := map[string]any{"name": "loadfile", "url": v.URL, "flags": "replace"}
	if v.HLS {
		// alamat HLS tanpa akhiran .m3u8 dikira daftar putar biasa: tiap potongannya diputar sebagai satu video. Hanya berlaku untuk
		// video ini; mpv mengembalikannya sendiri sesudahnya
		load["options"] = map[string]string{"demuxer-lavf-format": "hls"}
	}
	if _, err := c.send(load); err != nil {
		p.fail("Pemutar PC tidak siap.")
		return 0, err
	}
	return castID, nil
}

func (p *Player) fail(msg string) {
	p.mu.Lock()
	p.st.State, p.st.Error = "error", msg
	p.mu.Unlock()
}

// event dipanggil dari pembaca IPC; perintah balik ke mpv harus lewat goroutine lain.
func (p *Player) event(m ipcMsg) {
	p.mu.Lock()
	defer p.mu.Unlock()
	switch m.Event {
	case "client-message":
		if len(m.Args) != 2 || m.Args[0] != "ninonime-episode" || p.st.Ask != 0 {
			return
		}
		code, _ := strconv.Atoi(m.Args[1])
		for _, e := range p.eps {
			if e.Code == code {
				p.st.Ask = code
				go p.awaitEpisode(p.c, p.st.CastID, e)
				return
			}
		}
	case "property-change":
		p.property(m)
	case "log-message":
		if p.Log != nil && !strings.Contains(m.Text, "cookies") {
			// token biasanya ada di query alamat: jangan ikut tercatat
			p.Log(strings.TrimSpace(m.Prefix + ": " + urlQuery.ReplaceAllString(m.Text, "$1?…")))
		}
		if g := httpErr.FindStringSubmatch(m.Text); g != nil && p.st.State != "idle" {
			p.st.HTTP, _ = strconv.Atoi(g[1])
		}
	case "start-file":
		p.entry = m.EntryID
	case "file-loaded":
		p.opened = time.Since(p.begin)
		p.loaded = true // HP tetap melihat "loading" sampai gambar pertama tampil
		p.st.HTTP, p.st.Error = 0, ""
		if v := p.pend; v != nil {
			p.pend = nil
			go p.afterLoad(p.c, *v)
		}
	case "playback-restart":
		if p.loaded && !p.started {
			p.started = true
			took := time.Since(p.begin)
			log.Printf("putar: gambar pertama setelah %s", took.Round(time.Millisecond))
			if took > slowStart && p.Trace != nil {
				log.Printf("putar: mulai lambat, berkas terbuka setelah %s; %s", p.opened.Round(time.Millisecond), p.Trace(p.begin))
			}
			p.refresh()
			go p.toFront(p.c)
		}
	case "end-file":
		// "stop"/"redirect" = diganti atau ditutup sengaja; entri lama yang baru selesai tidak boleh menimpa video baru
		if (m.Reason != "eof" && m.Reason != "error") || (p.entry > 0 && m.EntryID > 0 && m.EntryID != p.entry) || p.entry == -1 {
			return
		}
		early := p.st.DurMs > 0 && p.st.PosMs < p.st.DurMs*9/10
		if m.Reason == "error" || p.st.HTTP >= 400 && early || !p.loaded {
			p.st.State, p.st.Error = "error", "Video ini gagal diputar di PC."
			if p.st.HTTP >= 400 {
				p.st.Error = fmt.Sprintf("Server video menolak PC (HTTP %d).", p.st.HTTP)
			}
			c, text := p.c, p.st.Error
			go p.say(c, text, 8000)
		} else {
			p.st.State = "ended"
			p.st.PosMs = p.st.DurMs
		}
		p.loaded = false
		p.startIdle()
	}
}

func (p *Player) property(m ipcMsg) {
	var f float64
	var b bool
	num := json.Unmarshal(m.Data, &f) == nil && string(m.Data) != "null"
	_ = json.Unmarshal(m.Data, &b)
	switch m.Name {
	case "time-pos":
		if num && p.loaded {
			p.st.PosMs = int64(max(f, 0) * 1000)
		}
	case "duration":
		if num && p.loaded {
			p.st.DurMs = int64(f * 1000)
		}
	case "volume":
		if num {
			p.st.Volume = int(f + .5)
		}
	case "speed":
		if num {
			p.st.Speed = f
		}
	case "pause":
		p.paused = b
	case "paused-for-cache":
		p.cacheing = b
	case "mute":
		p.st.Muted = b
	case "fullscreen":
		p.st.Full = b
	case lockProp:
		p.st.Locked = b
	case pinProp:
		p.st.Pinned = b
	case "track-list":
		var l []struct {
			ID       int64
			Type     string
			Title    string
			Lang     string
			Selected bool
		}
		if json.Unmarshal(m.Data, &l) != nil {
			return
		}
		p.st.Subs, p.st.Audios = []Track{}, []Track{}
		for _, t := range l {
			list, word := &p.st.Subs, "Subtitle "
			switch t.Type {
			case "sub":
			case "audio":
				list, word = &p.st.Audios, "Audio "
			default:
				continue
			}
			name := t.Title
			if name == "" {
				name = t.Lang
			}
			if name == "" {
				name = word + strconv.FormatInt(t.ID, 10)
			}
			*list = append(*list, Track{t.ID, name, t.Selected})
		}
	}
	p.refresh()
}

func (p *Player) refresh() {
	switch {
	case !p.loaded || !p.started:
	case p.paused:
		p.st.State = "paused"
	case p.cacheing:
		p.st.State = "buffering"
	default:
		p.st.State = "playing"
	}
}

// awaitEpisode: HP mengganti videonya sendiri setelah membaca permintaan ini. Tidak menjawab = pemakai diberi tahu dan boleh memilih lagi.
func (p *Player) awaitEpisode(c *ipc, castID int64, e Episode) {
	wait := p.AskWait
	if wait == 0 {
		wait = askWait
	}
	name := e.Label
	if _, err := strconv.Atoi(name); err == nil {
		name = "episode " + name
	}
	p.say(c, "Menyiapkan "+name+"…", int(wait/time.Millisecond))
	time.Sleep(wait)
	p.mu.Lock()
	quiet := p.c == c && p.st.CastID == castID && p.st.Ask == e.Code
	if quiet {
		p.st.Ask = 0
	}
	p.mu.Unlock()
	if quiet {
		p.say(c, "Belum ada jawaban dari HP. Coba buka NinoNime di HP.", 5000)
	}
}

// SetEpisodes mengisi daftar episode di pemutar. Milik video yang sudah diganti = ditolak.
func (p *Player) SetEpisodes(e Episodes) error {
	items := e.Items
	if items == nil {
		items = []Episode{}
	}
	p.mu.Lock()
	c, same := p.c, p.st.CastID == e.CastID
	if same {
		p.eps = items
	}
	p.mu.Unlock()
	if c == nil || !same {
		return errors.New("videonya sudah diganti")
	}
	_, err := c.cmd("set_property", epProp, map[string]any{"now": e.Now, "items": items})
	return err
}

// toFront: jendela dipaksa paling depan hanya sampai gambar pertama. Fokusnya diambil dulu; tanpa itu menu yang masih terbuka di
// aplikasi lain muncul lagi di atas video begitu paksaannya dilepas.
func (p *Player) toFront(c *ipc) {
	if raw, err := c.cmd("get_property", "window-id"); err == nil {
		var id int64
		if json.Unmarshal(raw, &id) == nil && id != 0 {
			if !focusWindow(uintptr(id)) {
				log.Print("putar: Windows menolak memindahkan fokus ke video")
			}
		}
	}
	if p.themed.Load() {
		_, _ = c.cmd("script-message", "tampil") // tetap di atas bila disematkan
	} else {
		_, _ = c.cmd("set_property", "ontop", false)
	}
}

// quietCursor: mpv baru menyembunyikan kursor setelah mouse bergerak di atas jendelanya. Saat Cast jendelanya muncul di bawah kursor
// yang diam, jadi kursornya digeser satu titik lalu dikembalikan; sesudah itu mpv menyembunyikannya sendiri.
func (p *Player) quietCursor(c *ipc, castID int64) {
	var id int64
	var last [2]int32
	for n, tries := 0, 0; n < 400 && tries < 12; n++ {
		p.mu.Lock()
		alive := p.c == c && p.st.CastID == castID && p.st.State != "error" && p.st.State != "ended" && p.st.State != "closed" && p.st.State != "idle"
		p.mu.Unlock()
		if !alive {
			return
		}
		if id == 0 {
			if raw, err := c.cmd("get_property", "window-id"); err == nil {
				_ = json.Unmarshal(raw, &id)
			}
		}
		if id != 0 {
			at, over := cursorOver(uintptr(id))
			if over && (tries == 0 || at == last) { // kursor yang sedang digerakkan pemakai dibiarkan
				nudgeCursor(at)
				tries++
			}
			last = at
		}
		if tries == 0 {
			time.Sleep(300 * time.Millisecond)
		} else {
			time.Sleep(1500 * time.Millisecond) // mpv menyembunyikannya setelah 1 detik diam
		}
	}
}

// subFormat memilih menurut akhiran alamat, selain itu WebVTT: sama dengan pemutar di HP (MediaHttp.kt).
func subFormat(raw string) string {
	path := strings.ToLower(raw)
	if i := strings.IndexAny(path, "?#"); i >= 0 {
		path = path[:i]
	}
	switch {
	case strings.HasSuffix(path, ".srt"):
		return "srt"
	case strings.HasSuffix(path, ".ass"), strings.HasSuffix(path, ".ssa"):
		return "ass"
	}
	return "webvtt"
}

func (p *Player) afterLoad(c *ipc, v Payload) {
	picked := false
	for _, s := range v.Subtitles {
		flag := "auto"
		if s.Default && !picked {
			flag, picked = "select", true
		}
		if v.HLS {
			_, _ = c.cmd("set_property", "demuxer-lavf-format", subFormat(s.URL)) // tanpa ini subtitlenya ikut dibaca sebagai HLS
		}
		_, _ = c.cmd("sub-add", s.URL, flag, s.Label, s.Lang) // subtitle yang gagal dimuat tidak menghentikan video
	}
}

// Control: pause · resume · seek (ms) · volume (0-100) · mute · speed · sub (id, 0 = mati) · audio (id) · fullscreen · lock · pin (1 = ya, 0 = tidak)
func (p *Player) Control(action string, val float64) error {
	p.mu.Lock()
	c, loaded := p.c, p.loaded
	p.mu.Unlock()
	if c == nil || !loaded {
		return errors.New("tidak ada video yang diputar")
	}
	var err error
	switch action {
	case "pause", "resume":
		_, err = c.cmd("set_property", "pause", action == "pause")
	case "seek":
		_, err = c.cmd("seek", max(val, 0)/1000, "absolute")
	case "volume":
		_, err = c.cmd("set_property", "volume", min(max(val, 0), 100))
	case "speed":
		_, err = c.cmd("set_property", "speed", min(max(val, 0.25), 4))
	case "sub":
		if val <= 0 {
			_, err = c.cmd("set_property", "sid", "no")
		} else if _, err = c.cmd("set_property", "sid", int64(val)); err == nil {
			_, err = c.cmd("set_property", "sub-visibility", true)
		}
	case "audio":
		_, err = c.cmd("set_property", "aid", int64(max(val, 1)))
	case "mute":
		_, err = c.cmd("set_property", "mute", val > 0)
	case "fullscreen":
		if p.themed.Load() {
			_, err = c.cmd("script-message", "penuh", yes(val > 0)) // skripnya membuka kunci jendela dulu
		} else {
			_, err = c.cmd("set_property", "fullscreen", val > 0)
		}
	case "lock", "pin":
		if !p.themed.Load() {
			return errors.New("tidak tersedia di tampilan bawaan mpv")
		}
		_, err = c.cmd("script-message", map[string]string{"lock": "kunci", "pin": "semat"}[action], yes(val > 0))
	default:
		return errors.New("perintah tidak dikenal")
	}
	return err
}

func yes(on bool) string {
	if on {
		return "ya"
	}
	return "tidak"
}

func (p *Player) Status() State {
	p.mu.Lock()
	defer p.mu.Unlock()
	s := p.st
	if s.State == "" {
		s.State = "idle"
	}
	if s.Subs == nil {
		s.Subs = []Track{}
	}
	if s.Audios == nil {
		s.Audios = []Track{}
	}
	return s
}

// Stop menutup pemutar dan mengembalikan keadaan terakhir (HP melanjutkan dari pos_ms).
func (p *Player) Stop() State {
	p.op.Lock()
	defer p.op.Unlock()
	p.mu.Lock()
	last := p.st
	p.st = State{State: "idle", CastID: last.CastID, Volume: last.Volume}
	p.loaded, p.entry = false, -1
	p.mu.Unlock()
	p.quit()
	if last.Subs == nil {
		last.Subs = []Track{}
	}
	if last.Audios == nil {
		last.Audios = []Track{}
	}
	return last
}

func (p *Player) quit() {
	p.mu.Lock()
	c, proc, gone := p.c, p.proc, p.gone
	p.c, p.proc, p.codeOn = nil, nil, false
	p.stopIdle()
	p.mu.Unlock()
	if c == nil {
		return
	}
	go func() { _, _ = c.cmd("quit") }()
	select { // ditunggu supaya mpv tidak tertinggal saat aplikasi ikut ditutup
	case <-gone:
	case <-time.After(3 * time.Second):
		_ = proc.Process.Kill()
		<-gone
	}
	_ = c.rw.Close()
}

// exited: jendela ditutup dari PC (atau mpv mati) → HP diberi tahu lewat state "closed" dengan posisi terakhir.
func (p *Player) exited(cmd *exec.Cmd) {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.proc != cmd {
		return
	}
	_ = p.c.rw.Close()
	p.c, p.proc, p.codeOn = nil, nil, false
	p.stopIdle()
	if p.loaded || p.st.State == "loading" {
		p.st.State = "closed"
	}
	p.loaded, p.entry = false, -1
}

func (p *Player) startIdle() {
	p.stopIdle()
	d := p.IdleQuit
	if d == 0 {
		d = time.Minute
	}
	id := p.st.CastID
	p.idle = time.AfterFunc(d, func() {
		p.op.Lock()
		defer p.op.Unlock()
		p.mu.Lock()
		same := p.st.CastID == id && !p.loaded && !p.codeOn && p.st.State != "loading"
		p.mu.Unlock()
		if same {
			p.quit()
		}
	})
}

func (p *Player) stopIdle() {
	if p.idle != nil {
		p.idle.Stop()
		p.idle = nil
	}
}

// OpenCode membuka jendela mpv untuk kode pemasangan; isinya digambar lewat DrawCode.
func (p *Player) OpenCode() error {
	p.op.Lock()
	defer p.op.Unlock()
	if _, err := p.ensure(); err != nil {
		return err
	}
	p.mu.Lock()
	p.codeOn = true
	p.mu.Unlock()
	return nil
}

// DrawCode mengganti isi layar kode. false = layar kode sudah tidak ada (terpasang, ditutup, atau diganti video).
func (p *Player) DrawCode(screen func(w float64) string) bool {
	p.draw.Lock() // berurutan dengan hideCode: gambar yang terlambat tidak boleh muncul lagi setelah kode disembunyikan
	defer p.draw.Unlock()
	p.mu.Lock()
	c, on := p.c, p.codeOn
	p.mu.Unlock()
	if c == nil || !on {
		return false
	}
	w := p.width(c)
	_, err := c.cmd("osd-overlay", 7, "ass-events", screen(w), int(w), 720)
	return err == nil
}

// width = lebar kanvas overlay untuk tinggi 720, mengikuti bentuk layar.
func (p *Player) width(c *ipc) float64 {
	var a float64
	if raw, err := c.cmd("get_property", "osd-dimensions/aspect"); err == nil && json.Unmarshal(raw, &a) == nil && a > 0.3 && a < 5 {
		return float64(int(720 * a))
	}
	return 1280
}

// HideCode dipanggil saat HP berhasil dipasangkan atau kodenya habis; jendela ditutup bila tidak sedang memutar.
func (p *Player) HideCode(msg string) {
	p.op.Lock()
	defer p.op.Unlock()
	p.mu.Lock()
	c, on, busy := p.c, p.codeOn, p.loaded || p.st.State == "loading"
	p.mu.Unlock()
	if c == nil || !on {
		return
	}
	p.hideCode(c)
	if msg != "" {
		p.say(c, msg, 3000)
	}
	if !busy {
		time.AfterFunc(3*time.Second, func() {
			p.op.Lock()
			defer p.op.Unlock()
			p.mu.Lock()
			free := p.c == c && !p.loaded && !p.codeOn && p.st.State != "loading"
			p.mu.Unlock()
			if free {
				p.quit()
			}
		})
	}
}

func (p *Player) hideCode(c *ipc) {
	p.draw.Lock()
	defer p.draw.Unlock()
	p.mu.Lock()
	on := p.codeOn
	p.codeOn = false
	p.mu.Unlock()
	if on {
		_, _ = c.cmd("osd-overlay", 7, "none", "")
	}
}

// Busy = video terbuka (termasuk dijeda) atau layar kode sedang tampil.
func (p *Player) Busy() bool {
	p.mu.Lock()
	defer p.mu.Unlock()
	return p.loaded || p.codeOn || p.st.State == "loading"
}
