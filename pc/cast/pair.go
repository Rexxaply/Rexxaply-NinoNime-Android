package cast

import (
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/hmac"
	"crypto/pbkdf2"
	"crypto/rand"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/hex"
	"encoding/json"
	"errors"
	"math/big"
	"os"
	"path/filepath"
	"sync"
	"time"
)

const (
	codeTTL      = 3 * time.Minute // tiap kode; sesudahnya berganti sendiri selama layar kode terbuka
	codeAttempts = 5
	kdfRounds    = 200_000
)

type phone struct {
	Name  string    `json:"name"`
	Hash  string    `json:"hash"` // sha256 token; token aslinya hanya ada di HP
	Since time.Time `json:"since"`
}

type config struct {
	Cert   []byte  `json:"cert"`
	Key    []byte  `json:"key"`
	Phones []phone `json:"phones"`
}

// Store menyimpan sertifikat PC dan daftar HP yang sudah dipasangkan.
type Store struct {
	mu       sync.Mutex
	path     string
	cfg      config
	fp       string
	code     string
	codeEnd  time.Time
	attempts int
	now      func() time.Time
	ttl      time.Duration
}

func OpenStore(dir string) (*Store, error) {
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return nil, err
	}
	s := &Store{path: filepath.Join(dir, "config.json"), now: time.Now, ttl: codeTTL}
	if raw, err := os.ReadFile(s.path); err == nil {
		_ = json.Unmarshal(raw, &s.cfg) // berkas rusak = mulai baru, HP dipasangkan ulang
	} else if !os.IsNotExist(err) {
		return nil, err
	}
	if _, err := s.Certificate(); err != nil {
		if err := s.newCert(); err != nil {
			return nil, err
		}
	}
	sum := sha256.Sum256(s.cfg.Cert)
	s.fp = hex.EncodeToString(sum[:])
	return s, nil
}

func (s *Store) newCert() error {
	key, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		return err
	}
	serial, err := rand.Int(rand.Reader, new(big.Int).Lsh(big.NewInt(1), 120))
	if err != nil {
		return err
	}
	t := x509.Certificate{
		SerialNumber: serial, Subject: pkix.Name{CommonName: "NinoNime PC"}, DNSNames: []string{"ninonime-pc"},
		NotBefore: time.Now().Add(-24 * time.Hour), NotAfter: time.Now().AddDate(30, 0, 0),
		KeyUsage: x509.KeyUsageDigitalSignature, ExtKeyUsage: []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth},
	}
	der, err := x509.CreateCertificate(rand.Reader, &t, &t, &key.PublicKey, key)
	if err != nil {
		return err
	}
	k, err := x509.MarshalECPrivateKey(key)
	if err != nil {
		return err
	}
	s.cfg = config{Cert: der, Key: k} // sertifikat baru = semua HP lama harus dipasangkan ulang
	return s.save()
}

func (s *Store) save() error {
	raw, err := json.Marshal(s.cfg)
	if err != nil {
		return err
	}
	tmp := s.path + ".tmp"
	if err := os.WriteFile(tmp, raw, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, s.path)
}

func (s *Store) Certificate() (tls.Certificate, error) {
	key, err := x509.ParseECPrivateKey(s.cfg.Key)
	if err != nil {
		return tls.Certificate{}, err
	}
	if _, err := x509.ParseCertificate(s.cfg.Cert); err != nil {
		return tls.Certificate{}, err
	}
	return tls.Certificate{Certificate: [][]byte{s.cfg.Cert}, PrivateKey: key}, nil
}

// Fingerprint = sha256 sertifikat (hex); HP menyematkannya saat dipasangkan.
func (s *Store) Fingerprint() string { return s.fp }

func (s *Store) PhoneCount() int { s.mu.Lock(); defer s.mu.Unlock(); return len(s.cfg.Phones) }

// NewCode membuka pemasangan: hanya bisa dipicu dari PC, berlaku 3 menit dan 5 percobaan. Kode yang hangus karena salah terus
// TIDAK langsung diganti (tunggu giliran berikutnya), supaya kode tidak bisa ditebak beruntun.
func (s *Store) NewCode() string {
	n, err := rand.Int(rand.Reader, big.NewInt(1_000_000))
	if err != nil {
		panic(err)
	}
	c := n.String()
	for len(c) < 6 {
		c = "0" + c
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	s.code, s.codeEnd, s.attempts = c, s.now().Add(s.ttl), codeAttempts
	return c
}

func (s *Store) lifetime() time.Duration { s.mu.Lock(); defer s.mu.Unlock(); return s.ttl }

func (s *Store) CancelCode() { s.mu.Lock(); s.code = ""; s.mu.Unlock() }

var (
	errClosed = errors.New("pemasangan belum dibuka di PC")
	errCode   = errors.New("kode salah")
)

// PairKey diturunkan dari kode, sidik jari sertifikat, dan nonce HP. Penyadap di tengah punya sertifikat lain, jadi buktinya
// tidak cocok; KDF lambat membuat menebak 6 angka dari bukti yang tertangkap tidak sempat dilakukan selama kode berlaku.
func PairKey(code, fp, nonce string) []byte {
	k, err := pbkdf2.Key(sha256.New, code, []byte("ninonime-cast|"+fp+"|"+nonce), kdfRounds, 32)
	if err != nil {
		panic(err)
	}
	return k
}

func Proof(key []byte, msg string) string {
	m := hmac.New(sha256.New, key)
	m.Write([]byte(msg))
	return hex.EncodeToString(m.Sum(nil))
}

// Pair memeriksa bukti HP; berhasil → token baru + bukti balik bahwa PC juga tahu kodenya.
func (s *Store) Pair(name, nonce, proof string) (token, pcProof string, err error) {
	if len(nonce) < 16 || len(nonce) > 128 {
		return "", "", errCode
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.code == "" || s.now().After(s.codeEnd) {
		s.code = ""
		return "", "", errClosed
	}
	s.attempts--
	key := PairKey(s.code, s.fp, nonce)
	if !hmac.Equal([]byte(Proof(key, "hp")), []byte(proof)) {
		if s.attempts <= 0 {
			s.code = ""
		}
		return "", "", errCode
	}
	raw := make([]byte, 32)
	if _, err := rand.Read(raw); err != nil {
		return "", "", err
	}
	token = hex.EncodeToString(raw)
	old := s.cfg.Phones
	s.cfg.Phones = append(append([]phone{}, old...), phone{Name: cleanText(name, 60), Hash: hashToken(token), Since: s.now()})
	if err := s.save(); err != nil {
		s.cfg.Phones = old
		return "", "", err
	}
	s.code = ""
	return token, Proof(key, "pc|"+token), nil
}

func hashToken(t string) string { h := sha256.Sum256([]byte(t)); return hex.EncodeToString(h[:]) }

func (s *Store) Allowed(token string) bool {
	if token == "" {
		return false
	}
	h := []byte(hashToken(token))
	s.mu.Lock()
	defer s.mu.Unlock()
	ok := false
	for _, p := range s.cfg.Phones {
		ok = hmac.Equal(h, []byte(p.Hash)) || ok
	}
	return ok
}

// Forget melepas satu HP (token) atau semua HP (token kosong).
func (s *Store) Forget(token string) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	var keep []phone
	if token != "" {
		h := hashToken(token)
		for _, p := range s.cfg.Phones {
			if p.Hash != h {
				keep = append(keep, p)
			}
		}
	}
	s.cfg.Phones = keep
	return s.save()
}

// CodeIs = kode ini masih yang aktif (belum dipakai / diganti).
func (s *Store) CodeIs(code string) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.code == code
}
