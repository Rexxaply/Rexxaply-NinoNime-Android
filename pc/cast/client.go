package cast

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"time"
)

// Client = sisi HP dari protokol. Dipakai uji otomatis dan cmd/hp; versi Android harus berperilaku sama.
type Client struct {
	Addr        string // host:port
	Fingerprint string // kosong = belum dipasangkan
	Token       string
}

func (c *Client) http(seen *string) *http.Client {
	return &http.Client{Timeout: 45 * time.Second, Transport: &http.Transport{DisableKeepAlives: true, TLSClientConfig: &tls.Config{
		InsecureSkipVerify: true, // diganti pencocokan sidik jari di bawah
		VerifyPeerCertificate: func(raw [][]byte, _ [][]*x509.Certificate) error {
			sum := sha256.Sum256(raw[0])
			fp := hex.EncodeToString(sum[:])
			if seen != nil {
				*seen = fp
			}
			if c.Fingerprint != "" && fp != c.Fingerprint {
				return errors.New("sertifikat PC berubah")
			}
			return nil
		},
	}}}
}

func (c *Client) Call(method, path string, in, out any) error {
	var body io.Reader
	if in != nil {
		raw, err := json.Marshal(in)
		if err != nil {
			return err
		}
		body = bytes.NewReader(raw)
	}
	req, err := http.NewRequest(method, "https://"+c.Addr+path, body)
	if err != nil {
		return err
	}
	req.Header.Set("Authorization", "Bearer "+c.Token)
	res, err := c.http(nil).Do(req)
	if err != nil {
		return err
	}
	defer res.Body.Close()
	if res.StatusCode != 200 {
		var e struct{ Error string }
		_ = json.NewDecoder(res.Body).Decode(&e)
		return fmt.Errorf("%d: %s", res.StatusCode, e.Error)
	}
	if out == nil {
		return nil
	}
	return json.NewDecoder(res.Body).Decode(out)
}

// Pair: ambil sidik jari lewat jabat tangan TLS, kirim bukti kode, lalu pastikan PC juga tahu kodenya.
func (c *Client) Pair(code, name string) error {
	var fp string
	conn, err := (&tls.Dialer{Config: c.http(&fp).Transport.(*http.Transport).TLSClientConfig}).DialContext(context.Background(), "tcp", c.Addr)
	if err != nil {
		return err
	}
	conn.Close()
	c.Fingerprint = fp
	n := make([]byte, 16)
	if _, err := rand.Read(n); err != nil {
		return err
	}
	nonce := hex.EncodeToString(n)
	key := PairKey(code, fp, nonce)
	var out struct{ Token, Proof string }
	if err := c.Call("POST", "/v1/pair", map[string]string{"name": name, "nonce": nonce, "proof": Proof(key, "hp")}, &out); err != nil {
		c.Fingerprint = ""
		return err
	}
	if out.Token == "" || out.Proof != Proof(key, "pc|"+out.Token) {
		c.Fingerprint = ""
		return errors.New("PC tidak bisa membuktikan kodenya")
	}
	c.Token = out.Token
	return nil
}

type Found struct {
	Name string `json:"name"`
	ID   string `json:"id"`
	Port int    `json:"port"`
	Host string `json:"-"`
}

// Discover menyiarkan pertanyaan ke to (mis. 255.255.255.255:47820) dan mengumpulkan jawaban selama d.
func Discover(to string, d time.Duration) ([]Found, error) {
	c, err := net.ListenPacket("udp4", ":0")
	if err != nil {
		return nil, err
	}
	defer c.Close()
	dst, err := net.ResolveUDPAddr("udp4", to)
	if err != nil {
		return nil, err
	}
	if _, err := c.WriteTo([]byte(Query), dst); err != nil {
		return nil, err
	}
	_ = c.SetReadDeadline(time.Now().Add(d))
	var l []Found
	buf := make([]byte, 1024)
	for {
		n, from, err := c.ReadFrom(buf)
		if err != nil {
			return l, nil
		}
		var f Found
		if json.Unmarshal(buf[:n], &f) == nil && f.Port > 0 {
			f.Host = from.(*net.UDPAddr).IP.String()
			l = append(l, f)
		}
	}
}
