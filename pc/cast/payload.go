// Package cast berisi inti NinoNime PC: penemuan di WiFi, pemasangan HP, dan pemutaran lewat mpv.
// Protokolnya dijelaskan di pc/PROTOKOL.md.
package cast

import (
	"errors"
	"fmt"
	"net/url"
	"strings"
)

// Subtitle terpisah (.vtt/.srt/.ass) yang ikut dimuat.
type Subtitle struct {
	URL     string `json:"url"`
	Label   string `json:"label"`
	Lang    string `json:"lang"`
	Default bool   `json:"default"`
}

// Payload = satu perintah putar dari HP. Headers WAJIB berisi header yang dipakai HP untuk stream yang sama
// (User-Agent, Referer, Origin, Cookie, ...); tanpa itu banyak server Direct membalas 403.
type Payload struct {
	V         int               `json:"v"`
	Title     string            `json:"title"`
	URL       string            `json:"url"`
	Headers   map[string]string `json:"headers"`
	StartMs   int64             `json:"start_ms"`
	Speed     float64           `json:"speed"`
	Subtitles []Subtitle        `json:"subtitles"`
	SubOff    bool              `json:"sub_off"`
	HLS       bool              `json:"hls"`
}

// Episodes = daftar episode judul yang sedang diputar, dikirim HP setelah videonya. Dipilih di PC → HP yang mencari dan mengirim videonya.
type Episodes struct {
	CastID int64     `json:"cast_id"`
	Now    int       `json:"now"`
	Items  []Episode `json:"items"`
}

type Episode struct {
	Code   int    `json:"code"`             // kode milik HP, dikembalikan apa adanya lewat "ask"
	Label  string `json:"label"`            // "8" atau "S2 · E1"
	Season int    `json:"season,omitempty"` // 0 = tanpa season
	No     int    `json:"no,omitempty"`     // nomor di dalam season
}

const maxEpisodes = 3000

func (e *Episodes) Validate() error {
	if len(e.Items) > maxEpisodes {
		return errors.New("daftar episode terlalu panjang")
	}
	for i := range e.Items {
		if e.Items[i].Code <= 0 || e.Items[i].Season < 0 || e.Items[i].No < 0 {
			return errors.New("kode episode tidak sah")
		}
		e.Items[i].Label = cleanText(e.Items[i].Label, 20)
	}
	return nil
}

const (
	maxHeaders   = 40
	maxHeaderLen = 8 << 10
	maxSubs      = 60
)

// Header yang diatur sendiri oleh pemutar per permintaan; nilai dari HP hanya akan merusaknya.
var skipHeaders = map[string]bool{
	"host": true, "connection": true, "content-length": true, "transfer-encoding": true, "te": true, "trailer": true,
	"upgrade": true, "keep-alive": true, "range": true, "accept-encoding": true, "proxy-authorization": true, "proxy-connection": true,
}

// mpvHeaders = header yang sudah dipilah menurut cara mpv meneruskannya.
type mpvHeaders struct {
	userAgent, referer string
	cookies            string   // format Set-Cookie untuk ffmpeg, terikat host
	fields             []string // "Nama: nilai" untuk http-header-fields
}

// Validate menolak payload yang tidak aman diteruskan ke mpv.
func (p *Payload) Validate() error {
	if p.V != 1 {
		return errors.New("versi payload tidak didukung")
	}
	if err := checkURL(p.URL); err != nil {
		return err
	}
	if len(p.Headers) > maxHeaders || len(p.Subtitles) > maxSubs {
		return errors.New("payload terlalu besar")
	}
	for k, v := range p.Headers {
		if !validHeaderName(k) || !validHeaderValue(v) {
			return fmt.Errorf("header tidak sah: %q", k)
		}
	}
	for _, s := range p.Subtitles {
		if err := checkURL(s.URL); err != nil {
			return fmt.Errorf("subtitle: %w", err)
		}
	}
	if p.StartMs < 0 {
		p.StartMs = 0
	}
	if p.Speed < 0.25 || p.Speed > 4 {
		p.Speed = 1
	}
	p.Title = cleanText(p.Title, 200)
	for i := range p.Subtitles {
		p.Subtitles[i].Label = cleanText(p.Subtitles[i].Label, 80)
		p.Subtitles[i].Lang = cleanText(p.Subtitles[i].Lang, 16)
	}
	return nil
}

// checkURL: hanya http/https. mpv juga mengerti file://, edl://, memory:// dll. yang tidak boleh dipicu dari jaringan.
func checkURL(raw string) error {
	if len(raw) > 16<<10 || strings.ContainsFunc(raw, func(r rune) bool { return r <= ' ' || r == 0x7f }) {
		return errors.New("alamat video tidak sah")
	}
	u, err := url.Parse(raw)
	if err != nil || u.Hostname() == "" || (u.Scheme != "http" && u.Scheme != "https") {
		return errors.New("alamat video harus http atau https")
	}
	return nil
}

func (p *Payload) splitHeaders() mpvHeaders {
	var h mpvHeaders
	for k, v := range p.Headers {
		if v = strings.TrimSpace(v); v == "" {
			continue
		}
		switch lk := strings.ToLower(k); {
		case lk == "user-agent":
			h.userAgent = v
		case lk == "referer":
			h.referer = v
		case lk == "cookie":
			h.cookies = cookiesFor(p.URL, v)
		case !skipHeaders[lk]:
			h.fields = append(h.fields, k+": "+v)
		}
	}
	return h
}

// cookiesFor mengubah header Cookie menjadi daftar yang terikat host video. Kalau dikirim sebagai header biasa, ffmpeg
// menempelkannya ke SEMUA host segmen & redirect; HP pun hanya mengirimnya ke host asal (lihat MediaHttp.kt).
func cookiesFor(rawURL, cookie string) string {
	u, err := url.Parse(rawURL)
	if err != nil {
		return ""
	}
	// ffmpeg baru membandingkan nama host saja, ffmpeg lama host:port persis seperti di URL; yang tidak cocok diabaikannya
	hosts := []string{u.Hostname()}
	if u.Host != u.Hostname() {
		hosts = append(hosts, u.Host)
	}
	var b strings.Builder
	for _, part := range strings.Split(cookie, ";") {
		if part = strings.TrimSpace(part); part != "" && strings.Contains(part, "=") {
			for _, h := range hosts {
				fmt.Fprintf(&b, "%s; path=/; domain=%s\n", part, h)
			}
		}
	}
	return b.String()
}

func validHeaderName(s string) bool {
	if s == "" || len(s) > 100 {
		return false
	}
	for _, r := range s {
		if !(r >= 'a' && r <= 'z' || r >= 'A' && r <= 'Z' || r >= '0' && r <= '9' || strings.ContainsRune("!#$%&'*+-.^_`|~", r)) {
			return false
		}
	}
	return true
}

func validHeaderValue(s string) bool {
	return len(s) <= maxHeaderLen && !strings.ContainsFunc(s, func(r rune) bool { return r < ' ' && r != '\t' || r == 0x7f })
}

func cleanText(s string, max int) string {
	s = strings.Map(func(r rune) rune {
		if r < ' ' || r == 0x7f {
			return -1
		}
		return r
	}, s)
	if r := []rune(s); len(r) > max {
		s = string(r[:max])
	}
	return s
}
