package cast

import (
	"context"
	"crypto/tls"
	"encoding/json"
	"log"
	"net"
	"net/http"
	"strings"
	"sync/atomic"
	"time"
)

const (
	HTTPSPort    = 47821
	DiscoverPort = 47820
	Query        = "NINONIME-CAST?1"
	maxBody      = 512 << 10
)

// App menyatukan penyimpanan, pemutar, dan server.
type App struct {
	Store   *Store
	Player  *Player
	Name    string // nama PC yang tampil di HP
	pairing atomic.Bool
}

func reply(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}

func fail(w http.ResponseWriter, code int, msg string) {
	reply(w, code, map[string]string{"error": msg})
}

func read(w http.ResponseWriter, r *http.Request, v any) bool {
	d := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxBody))
	if err := d.Decode(v); err != nil {
		fail(w, http.StatusBadRequest, "isi permintaan tidak sah")
		return false
	}
	return true
}

func (a *App) Handler() http.Handler {
	m := http.NewServeMux()
	m.HandleFunc("POST /v1/pair", func(w http.ResponseWriter, r *http.Request) {
		var in struct{ Name, Nonce, Proof string }
		if !read(w, r, &in) {
			return
		}
		token, proof, err := a.Store.Pair(in.Name, in.Nonce, in.Proof)
		log.Printf("pasangkan dari %s: %v", r.RemoteAddr, err)
		if err != nil {
			fail(w, http.StatusForbidden, err.Error())
			return
		}
		reply(w, 200, map[string]string{"token": token, "proof": proof, "name": a.Name})
		go a.Player.HideCode("HP terhubung: " + cleanText(in.Name, 60))
	})
	m.HandleFunc("DELETE /v1/pair", a.auth(func(w http.ResponseWriter, r *http.Request) {
		if err := a.Store.Forget(bearer(r)); err != nil {
			fail(w, 500, "gagal menyimpan")
			return
		}
		reply(w, 200, map[string]bool{"ok": true})
	}))
	m.HandleFunc("POST /v1/play", a.auth(func(w http.ResponseWriter, r *http.Request) {
		var p Payload
		if !read(w, r, &p) {
			return
		}
		if err := p.Validate(); err != nil {
			fail(w, http.StatusBadRequest, err.Error())
			return
		}
		id, err := a.Player.Play(p)
		if err != nil {
			log.Print("putar: ", err)
			fail(w, 500, "Pemutar PC tidak bisa dibuka.")
			return
		}
		reply(w, 200, map[string]int64{"cast_id": id})
	}))
	m.HandleFunc("POST /v1/episodes", a.auth(func(w http.ResponseWriter, r *http.Request) {
		var e Episodes
		if !read(w, r, &e) {
			return
		}
		if err := e.Validate(); err != nil {
			fail(w, http.StatusBadRequest, err.Error())
			return
		}
		if err := a.Player.SetEpisodes(e); err != nil {
			fail(w, http.StatusConflict, err.Error())
			return
		}
		reply(w, 200, map[string]bool{"ok": true})
	}))
	m.HandleFunc("GET /v1/status", a.auth(func(w http.ResponseWriter, r *http.Request) { reply(w, 200, a.Player.Status()) }))
	m.HandleFunc("POST /v1/control", a.auth(func(w http.ResponseWriter, r *http.Request) {
		var in struct {
			Action string
			Value  float64
		}
		if !read(w, r, &in) {
			return
		}
		if in.Action == "stop" {
			reply(w, 200, a.Player.Stop())
			return
		}
		if err := a.Player.Control(in.Action, in.Value); err != nil {
			fail(w, http.StatusConflict, err.Error())
			return
		}
		reply(w, 200, map[string]bool{"ok": true})
	}))
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !fromLAN(r.RemoteAddr) {
			fail(w, http.StatusForbidden, "hanya jaringan lokal")
			return
		}
		m.ServeHTTP(w, r)
	})
}

func bearer(r *http.Request) string {
	t, ok := strings.CutPrefix(r.Header.Get("Authorization"), "Bearer ")
	if !ok {
		return ""
	}
	return t
}

func (a *App) auth(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if !a.Store.Allowed(bearer(r)) {
			fail(w, http.StatusUnauthorized, "HP ini belum dipasangkan")
			return
		}
		next(w, r)
	}
}

func fromLAN(addr string) bool {
	host, _, err := net.SplitHostPort(addr)
	if err != nil {
		return false
	}
	host, _, _ = strings.Cut(host, "%")
	return isLocalIP(net.ParseIP(host))
}

// Serve menjalankan server HTTPS dan penjawab penemuan sampai ctx selesai.
func (a *App) Serve(ctx context.Context, ln net.Listener, udp net.PacketConn) error {
	cert, err := a.Store.Certificate()
	if err != nil {
		return err
	}
	srv := &http.Server{
		Handler: a.Handler(), ReadHeaderTimeout: 10 * time.Second, ReadTimeout: 20 * time.Second, WriteTimeout: 40 * time.Second,
		IdleTimeout: 2 * time.Minute, MaxHeaderBytes: 16 << 10, ErrorLog: log.New(log.Writer(), "", log.LstdFlags), // jabat tangan yang gagal tercatat di log.txt
		TLSConfig: &tls.Config{Certificates: []tls.Certificate{cert}, MinVersion: tls.VersionTLS12},
	}
	if udp != nil {
		go a.discover(udp, ln.Addr().(*net.TCPAddr).Port)
	}
	go func() {
		<-ctx.Done()
		srv.Close()
		if udp != nil {
			udp.Close()
		}
		a.Player.Stop()
	}()
	return srv.ServeTLS(ln, "", "")
}

// discover menjawab siaran UDP dari HP dengan nama & port PC. Tidak memuat rahasia; id dipakai HP mengenali PC yang sama.
func (a *App) discover(c net.PacketConn, port int) {
	ans, _ := json.Marshal(map[string]any{"v": 1, "name": a.Name, "id": a.Store.Fingerprint()[:16], "port": port})
	buf := make([]byte, 512)
	for {
		n, from, err := c.ReadFrom(buf)
		if err != nil {
			if ne, ok := err.(net.Error); ok && (ne.Timeout() || !strings.Contains(err.Error(), "closed")) {
				time.Sleep(100 * time.Millisecond) // Windows melaporkan ICMP "port unreachable" sebagai galat baca; lanjut saja
				continue
			}
			return
		}
		if string(buf[:n]) == Query && fromLAN(from.String()) {
			_, _ = c.WriteTo(ans, from)
		}
	}
}
