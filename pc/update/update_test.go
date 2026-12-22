package update

import (
	"bytes"
	"compress/gzip"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"testing"
	"time"
)

func TestNewer(t *testing.T) {
	for _, c := range []struct {
		a, b string
		want bool
	}{{"0.1.10", "0.1.9", true}, {"0.1.9", "0.1.10", false}, {"0.1.9", "0.1.9", false}, {"1.0", "0.9.9", true}, {"0.1.9.1", "0.1.9", true}, {"x", "0.1", false}, {"0.2", "dev", false}, {"", "0.1", false}} {
		if Newer(c.a, c.b) != c.want {
			t.Errorf("%q > %q", c.a, c.b)
		}
	}
}

func sum(b []byte) File {
	h := sha256.Sum256(b)
	return File{Size: int64(len(b)), SHA256: hex.EncodeToString(h[:])}
}

type rel struct {
	files map[string][]byte
	info  Info
}

func (r *rel) put(t *testing.T, script string) {
	var b bytes.Buffer
	z := gzip.NewWriter(&b)
	_, _ = z.Write([]byte(script))
	z.Close()
	r.files[appFile] = b.Bytes()
	r.info.App = sum(b.Bytes())
	r.save(t)
}

func (r *rel) save(t *testing.T) {
	raw, err := json.Marshal(r.info)
	if err != nil {
		t.Fatal(err)
	}
	r.files[manifest] = raw
}

func setup(t *testing.T) (*Updater, *rel) {
	if runtime.GOOS == "windows" {
		t.Skip("memakai skrip sh; di Windows diuji lewat pemasang di CI")
	}
	r := &rel{files: map[string][]byte{setupFile: []byte("#!/bin/sh\necho \"$@\" > \"$0.dijalankan\"\n")}, info: Info{Version: "0.2.0", Notes: []string{"a"}, Engine: "E1"}}
	r.info.Setup = sum(r.files[setupFile])
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, q *http.Request) {
		if b, ok := r.files[strings.TrimPrefix(q.URL.Path, "/")]; ok {
			_, _ = w.Write(b)
		} else {
			w.WriteHeader(404)
		}
	}))
	t.Cleanup(srv.Close)
	dir := t.TempDir()
	exe := filepath.Join(dir, "NinoNimePC.exe")
	_ = os.WriteFile(exe, []byte("lama"), 0o755)
	_ = os.Mkdir(filepath.Join(dir, "mpv"), 0o755)
	_ = os.WriteFile(filepath.Join(dir, "mpv", "versi.txt"), []byte("E1\r\n"), 0o644)
	return New(srv.URL+"/", "0.1.0", exe, filepath.Join(dir, "sementara")), r
}

const good = "#!/bin/sh\nif [ \"$1\" = -versi ]; then echo 0.2.0; else echo \"$1\" > \"$0.jalan\"; fi\n"

func await(t *testing.T, path string) string {
	t.Helper()
	for i := 0; i < 100; i++ {
		if b, err := os.ReadFile(path); err == nil && len(b) > 0 {
			return strings.TrimSpace(string(b))
		}
		time.Sleep(30 * time.Millisecond)
	}
	t.Fatal("tidak muncul: ", path)
	return ""
}

func TestInstallApp(t *testing.T) {
	u, r := setup(t)
	r.put(t, good)
	i, err := u.Check(context.Background())
	if err != nil || i == nil || i.Version != "0.2.0" {
		t.Fatal(i, err)
	}
	if err := u.Install(context.Background(), i); err != nil {
		t.Fatal(err)
	}
	if b, _ := os.ReadFile(u.Exe); string(b) != good || u.Progress() != 100 {
		t.Fatal("aplikasi tidak terganti")
	}
	if a := await(t, u.Exe+".jalan"); a != "-diperbarui" {
		t.Fatal(a)
	}
	u.Clean()
	if _, err := os.Stat(oldName(u.Exe)); err == nil {
		t.Fatal("versi lama tidak dibersihkan")
	}
	u.Version = "0.2.0"
	if i, err := u.Check(context.Background()); i != nil || err != nil {
		t.Fatal("versi sama ditawarkan lagi", i, err)
	}
}

func TestInstallSetupWhenEngineChanges(t *testing.T) {
	u, r := setup(t)
	r.info.Engine = "E2"
	r.put(t, good)
	i, err := u.Check(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	if err := u.Install(context.Background(), i); err != nil {
		t.Fatal(err)
	}
	if a := await(t, filepath.Join(u.Dir, setupFile+".dijalankan")); !strings.Contains(a, "/VERYSILENT") || !strings.Contains(a, "/UPDATE=1") || !strings.Contains(a, "/TASKS=") {
		t.Fatal(a)
	}
}

func TestBadUpdateKeepsOld(t *testing.T) {
	for name, f := range map[string]func(*testing.T, *rel){
		"isi diubah": func(t *testing.T, r *rel) {
			r.put(t, good)
			r.files[appFile][20] ^= 1
		},
		"lebih panjang": func(t *testing.T, r *rel) { r.put(t, good); r.files[appFile] = append(r.files[appFile], 0) },
		"rusak":         func(t *testing.T, r *rel) { r.put(t, "#!/bin/sh\nexit 1\n") },
		"versi lain":    func(t *testing.T, r *rel) { r.put(t, "#!/bin/sh\necho 0.1.5\n") },
		"hilang":        func(t *testing.T, r *rel) { r.put(t, good); delete(r.files, appFile) },
	} {
		t.Run(name, func(t *testing.T) {
			u, r := setup(t)
			f(t, r)
			i, err := u.Check(context.Background())
			if err != nil {
				t.Fatal(err)
			}
			if u.Install(context.Background(), i) == nil {
				t.Fatal("seharusnya gagal")
			}
			if b, _ := os.ReadFile(u.Exe); string(b) != "lama" {
				t.Fatal("versi lama hilang")
			}
			if l, _ := filepath.Glob(u.Exe + ".*"); len(l) != 0 {
				t.Fatal("sisa berkas: ", l)
			}
		})
	}
}

func TestCancel(t *testing.T) {
	u, r := setup(t)
	r.put(t, good)
	i, _ := u.Check(context.Background())
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	if u.Install(ctx, i) == nil {
		t.Fatal("pembatalan diabaikan")
	}
	if b, _ := os.ReadFile(u.Exe); string(b) != "lama" {
		t.Fatal("versi lama hilang")
	}
}
