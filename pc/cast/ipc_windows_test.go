package cast

import (
	"bufio"
	"os"
	"strings"
	"syscall"
	"testing"
	"time"
)

var createPipe = kernel32.NewProc("CreateNamedPipeW")
var connectPipe = kernel32.NewProc("ConnectNamedPipe")

// Perintah harus tetap terkirim selagi pembaca menunggu (dupleks): alasan pipa memakai I/O overlapped.
func TestPipeDuplex(t *testing.T) {
	name := pipeName("uji")
	p, _ := syscall.UTF16PtrFromString(name)
	h, _, err := createPipe.Call(ptr(p), 3, 0, 1, 4096, 4096, 0, 0)
	if syscall.Handle(h) == syscall.InvalidHandle {
		t.Fatal(err)
	}
	go func() {
		connectPipe.Call(h, 0)
		f := os.NewFile(h, name)
		sc := bufio.NewScanner(f)
		for sc.Scan() {
			id := sc.Text()[strings.Index(sc.Text(), `"request_id":`)+13:]
			id = strings.TrimRight(id, "}")
			_, _ = f.WriteString(`{"event":"start-file","playlist_entry_id":7}` + "\n" + `{"error":"success","data":"` + strings.Repeat("x", 9000) + `","request_id":` + id + "}\n")
		}
	}()
	rw, err2 := dialPipe(name)
	if err2 != nil {
		t.Fatal(err2)
	}
	ev := make(chan ipcMsg, 10)
	c := newIPC(rw, func(m ipcMsg) { ev <- m })
	time.Sleep(200 * time.Millisecond) // pembaca sudah menunggu
	for i := 0; i < 3; i++ {
		d, err := c.cmd("get_property", "x")
		if err != nil || len(d) != 9002 {
			t.Fatal(len(d), err)
		}
		if m := <-ev; m.EntryID != 7 {
			t.Fatal(m)
		}
	}
	rw.Close()
	if _, err := c.cmd("x"); err == nil {
		t.Fatal("pipa tertutup harus gagal")
	}
}
