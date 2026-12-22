package cast

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"log"
	"net"
	"net/http"
	"net/url"
	"strings"
	"sync"
	"time"
)

// NetProxy = proxy kecil di 127.0.0.1 yang dipakai mpv. Gunanya satu: nama host diterjemahkan lewat DNS terenkripsi (DoH)
// seperti di HP, jadi CDN yang diblokir DNS provider tetap bisa dibuka di PC. Isi HTTPS tidak dibuka (hanya diteruskan).
type NetProxy struct {
	Addr         string
	allowPrivate bool // hanya untuk uji
	ln           net.Listener
	tr           *http.Transport
	mu           sync.Mutex
	cache        map[string]dnsEntry
	doh          *http.Client
	servers      []string
}

type dnsEntry struct {
	ips []string
	end time.Time
}

func StartNetProxy(allowPrivate bool) (*NetProxy, error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return nil, err
	}
	p := &NetProxy{Addr: ln.Addr().String(), allowPrivate: allowPrivate, ln: ln, cache: map[string]dnsEntry{},
		doh:     &http.Client{Timeout: 5 * time.Second},
		servers: []string{"https://1.1.1.1/dns-query", "https://8.8.8.8/resolve", "https://9.9.9.9:5053/dns-query"}}
	p.tr = &http.Transport{DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) { return p.dial(ctx, addr) },
		DisableCompression: true, ResponseHeaderTimeout: 30 * time.Second, MaxIdleConnsPerHost: 8, IdleConnTimeout: 60 * time.Second}
	go (&http.Server{Handler: p, ReadHeaderTimeout: 10 * time.Second}).Serve(ln)
	return p, nil
}

func (p *NetProxy) Close() { p.ln.Close(); p.tr.CloseIdleConnections() }

func (p *NetProxy) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	if r.Method == http.MethodConnect {
		p.tunnel(w, r)
		return
	}
	if r.URL.Scheme != "http" || r.URL.Host == "" {
		http.Error(w, "proxy", http.StatusBadRequest)
		return
	}
	out := r.Clone(r.Context())
	out.RequestURI = ""
	for _, h := range []string{"Connection", "Proxy-Connection", "Proxy-Authorization", "Keep-Alive"} {
		out.Header.Del(h)
	}
	res, err := p.tr.RoundTrip(out)
	if err != nil {
		http.Error(w, "gagal menghubungi server", http.StatusBadGateway)
		return
	}
	defer res.Body.Close()
	for k, v := range res.Header {
		w.Header()[k] = v
	}
	w.WriteHeader(res.StatusCode)
	_, _ = io.Copy(w, res.Body)
}

func (p *NetProxy) tunnel(w http.ResponseWriter, r *http.Request) {
	up, err := p.dial(r.Context(), r.Host)
	if err != nil {
		http.Error(w, "gagal menghubungi server", http.StatusBadGateway)
		return
	}
	defer up.Close()
	c, buf, err := http.NewResponseController(w).Hijack()
	if err != nil {
		return
	}
	defer c.Close()
	if _, err := io.WriteString(c, "HTTP/1.1 200 OK\r\n\r\n"); err != nil {
		return
	}
	done := make(chan struct{}, 2)
	go func() { _, _ = io.Copy(up, buf); closeWrite(up); done <- struct{}{} }()
	go func() { _, _ = io.Copy(c, up); closeWrite(c); done <- struct{}{} }()
	<-done
	<-done
}

func closeWrite(c net.Conn) {
	if t, ok := c.(*net.TCPConn); ok {
		_ = t.CloseWrite()
	}
}

func (p *NetProxy) dial(ctx context.Context, addr string) (net.Conn, error) {
	host, port, err := net.SplitHostPort(addr)
	if err != nil {
		return nil, err
	}
	ips := []string{host}
	if net.ParseIP(host) == nil {
		if ips, err = p.lookup(ctx, strings.ToLower(host)); err != nil {
			return nil, err
		}
	}
	last := errors.New("alamat tidak ditemukan")
	for i, ip := range ips {
		if i == 4 {
			break
		}
		// HP (atau playlist jahat) tidak boleh memakai PC ini untuk menjangkau router / perangkat lain di rumah
		if !p.allowPrivate && isLocalIP(net.ParseIP(ip)) {
			last = errors.New("alamat lokal ditolak")
			continue
		}
		c, err := (&net.Dialer{Timeout: 10 * time.Second, KeepAlive: 30 * time.Second}).DialContext(ctx, "tcp", net.JoinHostPort(ip, port))
		if err == nil {
			return c, nil
		}
		last = err
	}
	return nil, last
}

func (p *NetProxy) lookup(ctx context.Context, host string) ([]string, error) {
	p.mu.Lock()
	e, ok := p.cache[host]
	p.mu.Unlock()
	if ok && time.Now().Before(e.end) {
		return e.ips, nil
	}
	if host != "localhost" {
		start := time.Now()
		if ips, ttl := p.race(ctx, host); len(ips) > 0 {
			p.mu.Lock()
			if len(p.cache) > 500 {
				p.cache = map[string]dnsEntry{}
			}
			p.cache[host] = dnsEntry{ips, time.Now().Add(ttl)}
			p.mu.Unlock()
			if d := time.Since(start); d > time.Second {
				log.Printf("dns %s: %s", host, d.Round(time.Millisecond))
			}
			return ips, nil
		}
		log.Printf("dns %s: DoH tidak menjawab, memakai DNS Windows", host)
	}
	return net.DefaultResolver.LookupHost(ctx, host) // DoH tak terjangkau: DNS bawaan Windows
}

// race bertanya ke semua server DoH sekaligus dan memakai jawaban pertama: salah satunya sering diblokir provider, dan menunggunya
// satu per satu membuat video terlambat berdetik-detik.
func (p *NetProxy) race(ctx context.Context, host string) ([]string, time.Duration) {
	type answer struct {
		ips []string
		ttl time.Duration
	}
	ctx, cancel := context.WithTimeout(ctx, 4*time.Second)
	defer cancel()
	ch := make(chan answer, len(p.servers))
	for _, base := range p.servers {
		go func() {
			ips, ttl, err := p.dohQuery(ctx, base, host)
			if err != nil {
				ips = nil
			}
			ch <- answer{ips, ttl}
		}()
	}
	for range p.servers {
		if a := <-ch; len(a.ips) > 0 {
			return a.ips, a.ttl
		}
	}
	return nil, 0
}

// Warm menerjemahkan alamat lebih awal, selagi pemutar masih dibuka.
func (p *NetProxy) Warm(rawURL string) {
	if u, err := url.Parse(rawURL); err == nil && u.Hostname() != "" && net.ParseIP(u.Hostname()) == nil {
		go func() { _, _ = p.lookup(context.Background(), strings.ToLower(u.Hostname())) }()
	}
}

func (p *NetProxy) dohQuery(ctx context.Context, base, host string) ([]string, time.Duration, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, base+"?type=A&name="+url.QueryEscape(host), nil)
	if err != nil {
		return nil, 0, err
	}
	req.Header.Set("Accept", "application/dns-json")
	res, err := p.doh.Do(req)
	if err != nil {
		return nil, 0, err
	}
	defer res.Body.Close()
	var out struct {
		Answer []struct {
			Type int
			TTL  int
			Data string `json:"data"`
		}
	}
	if err := json.NewDecoder(io.LimitReader(res.Body, 64<<10)).Decode(&out); err != nil {
		return nil, 0, err
	}
	var ips []string
	ttl := 600
	for _, a := range out.Answer {
		if a.Type == 1 && net.ParseIP(a.Data) != nil {
			ips = append(ips, a.Data)
			ttl = min(ttl, a.TTL)
		}
	}
	return ips, time.Duration(max(ttl, 60)) * time.Second, nil
}

func isLocalIP(ip net.IP) bool {
	return ip == nil || ip.IsLoopback() || ip.IsPrivate() || ip.IsLinkLocalUnicast() || ip.IsUnspecified() || ip.IsMulticast()
}
