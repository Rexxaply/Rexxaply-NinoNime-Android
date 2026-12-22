// Package update memeriksa, mengunduh, dan memasang versi baru NinoNime PC dari rilis GitHub.
package update

import (
	"compress/gzip"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"sync/atomic"
	"time"
)

// Nama berkas tetap: alamat unduhan tidak pernah diambil dari isi update.json.
const (
	manifest  = "update.json"
	appFile   = "NinoNimePC.exe.gz"
	setupFile = "NinoNime-PC-Setup.exe"
	maxSize   = 300 << 20
)

type File struct {
	Size   int64  `json:"size"`
	SHA256 string `json:"sha256"`
}

// Info = isi update.json di rilis.
type Info struct {
	Version string   `json:"version"`
	Notes   []string `json:"notes"`
	Engine  string   `json:"engine"` // sidik jari paket mpv; sama dengan yang terpasang = cukup ganti aplikasinya
	App     File     `json:"app"`
	Setup   File     `json:"setup"`
}

type Updater struct {
	Base    string // folder unduhan rilis, diakhiri "/"
	Version string // versi yang sedang berjalan
	Exe     string // lokasi NinoNimePC.exe
	Dir     string // folder kerja sementara
	HTTP    *http.Client
	done    atomic.Int64
	total   atomic.Int64
}

func New(base, version, exe, dir string) *Updater {
	t := http.DefaultTransport.(*http.Transport).Clone()
	t.ResponseHeaderTimeout = 20 * time.Second
	return &Updater{Base: base, Version: version, Exe: exe, Dir: dir, HTTP: &http.Client{Transport: t}}
}

// Progress = bagian yang sudah terunduh (0..100).
func (u *Updater) Progress() int {
	if t := u.total.Load(); t > 0 {
		return int(min(u.done.Load()*100/t, 100))
	}
	return 0
}

// Newer membandingkan versi bertitik angka demi angka; bentuk yang tidak dikenal dianggap bukan versi baru.
func Newer(a, b string) bool {
	x, okA := parts(a)
	y, okB := parts(b)
	if !okA || !okB {
		return false
	}
	for i := 0; i < max(len(x), len(y)); i++ {
		var p, q int
		if i < len(x) {
			p = x[i]
		}
		if i < len(y) {
			q = y[i]
		}
		if p != q {
			return p > q
		}
	}
	return false
}

func parts(v string) ([]int, bool) {
	var out []int
	for _, s := range strings.Split(v, ".") {
		n, err := strconv.Atoi(s)
		if err != nil || n < 0 {
			return nil, false
		}
		out = append(out, n)
	}
	return out, true
}

func (u *Updater) get(ctx context.Context, name string) (io.ReadCloser, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, u.Base+name, nil)
	if err != nil {
		return nil, err
	}
	res, err := u.HTTP.Do(req)
	if err != nil {
		return nil, err
	}
	if res.StatusCode != http.StatusOK {
		res.Body.Close()
		return nil, fmt.Errorf("server update membalas %d", res.StatusCode)
	}
	return res.Body, nil
}

// Check mengembalikan rilis yang lebih baru, atau nil bila sudah terbaru.
func (u *Updater) Check(ctx context.Context) (*Info, error) {
	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()
	body, err := u.get(ctx, manifest)
	if err != nil {
		return nil, err
	}
	defer body.Close()
	var i Info
	if err := json.NewDecoder(io.LimitReader(body, 256<<10)).Decode(&i); err != nil {
		return nil, fmt.Errorf("info update rusak: %w", err)
	}
	if !Newer(i.Version, u.Version) {
		return nil, nil
	}
	for _, f := range []File{i.App, i.Setup} {
		if f.Size <= 0 || f.Size > maxSize || len(f.SHA256) != 64 {
			return nil, errors.New("info update tidak lengkap")
		}
	}
	return &i, nil
}

// download menyimpan berkas dan memastikan ukuran & SHA-256-nya sama dengan update.json.
func (u *Updater) download(ctx context.Context, name string, f File) (string, error) {
	if err := os.MkdirAll(u.Dir, 0o700); err != nil {
		return "", err
	}
	u.done.Store(0)
	u.total.Store(f.Size)
	// tersendat 60 detik tanpa data = batal, supaya tidak menggantung selamanya
	ctx, cancel := context.WithCancelCause(ctx)
	defer cancel(nil)
	stall := time.AfterFunc(time.Minute, func() { cancel(errors.New("unduhan terputus")) })
	defer stall.Stop()
	body, err := u.get(ctx, name)
	if err != nil {
		return "", why(ctx, err)
	}
	defer body.Close()
	path := filepath.Join(u.Dir, name)
	out, err := os.OpenFile(path, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o700)
	if err != nil {
		return "", err
	}
	h := sha256.New()
	n, err := io.Copy(io.MultiWriter(out, h, progress{u, stall}), io.LimitReader(body, f.Size+1))
	if e := out.Close(); err == nil {
		err = e
	}
	if err == nil && (n != f.Size || !strings.EqualFold(hex.EncodeToString(h.Sum(nil)), f.SHA256)) {
		err = errors.New("berkas unduhan tidak cocok dengan rilisnya, coba lagi nanti")
	}
	if err != nil {
		os.Remove(path)
		return "", why(ctx, err)
	}
	return path, nil
}

func why(ctx context.Context, err error) error {
	if c := context.Cause(ctx); c != nil {
		return c
	}
	return err
}

type progress struct {
	u     *Updater
	stall *time.Timer
}

func (p progress) Write(b []byte) (int, error) {
	p.u.done.Add(int64(len(b)))
	p.stall.Reset(time.Minute)
	return len(b), nil
}

// Install mengunduh dan memasang versi baru. Bila berhasil, proses pengganti sudah dijalankan dan aplikasi ini harus segera keluar.
func (u *Updater) Install(ctx context.Context, i *Info) error {
	engine, _ := os.ReadFile(filepath.Join(filepath.Dir(u.Exe), "mpv", "versi.txt"))
	if i.Engine == "" || strings.TrimSpace(string(engine)) != i.Engine {
		setup, err := u.download(ctx, setupFile, i.Setup)
		if err != nil {
			return err
		}
		// TASKS kosong: pilihan pengguna (jalan otomatis, firewall) dibiarkan seperti semula
		return exec.Command(setup, "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/TASKS=", "/UPDATE=1").Start()
	}
	gz, err := u.download(ctx, appFile, i.App)
	if err != nil {
		return err
	}
	defer os.Remove(gz)
	next := u.Exe + ".baru.exe" // folder yang sama supaya penggantiannya cukup ganti nama
	if err := gunzip(gz, next); err != nil {
		os.Remove(next)
		return err
	}
	if err := verify(ctx, next, i.Version); err != nil {
		os.Remove(next)
		return err
	}
	if err := swap(u.Exe, next); err != nil {
		os.Remove(next)
		return err
	}
	if err := exec.Command(u.Exe, "-diperbarui").Start(); err != nil {
		return errors.Join(err, swapBack(u.Exe))
	}
	return nil
}

func gunzip(from, to string) error {
	in, err := os.Open(from)
	if err != nil {
		return err
	}
	defer in.Close()
	z, err := gzip.NewReader(in)
	if err != nil {
		return err
	}
	out, err := os.OpenFile(to, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o755)
	if err != nil {
		return err
	}
	n, err := io.Copy(out, io.LimitReader(z, maxSize+1))
	if err == nil && n > maxSize {
		err = errors.New("berkas update terlalu besar")
	}
	if e := out.Close(); err == nil {
		err = e
	}
	return err
}

// verify menjalankan berkas baru dengan -versi: kalau tidak bisa dijalankan di PC ini, versi lama tetap dipakai.
func verify(ctx context.Context, exe, want string) error {
	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()
	out, err := exec.CommandContext(ctx, exe, "-versi").Output()
	if err != nil {
		return fmt.Errorf("versi baru tidak bisa dijalankan: %w", err)
	}
	if strings.TrimSpace(string(out)) != want {
		return errors.New("versi baru tidak sesuai")
	}
	return nil
}

func oldName(exe string) string { return exe + ".lama" }

// swap: Windows melarang menimpa .exe yang sedang berjalan, tapi boleh mengganti namanya.
func swap(exe, next string) error {
	old := oldName(exe)
	_ = os.Remove(old)
	if err := os.Rename(exe, old); err != nil {
		return err
	}
	if err := os.Rename(next, exe); err != nil {
		return errors.Join(err, os.Rename(old, exe))
	}
	return nil
}

func swapBack(exe string) error {
	if err := os.Remove(exe); err != nil {
		return err
	}
	return os.Rename(oldName(exe), exe)
}

// Clean membuang sisa pembaruan sebelumnya.
func (u *Updater) Clean() {
	_ = os.Remove(oldName(u.Exe))
	_ = os.RemoveAll(u.Dir)
}
