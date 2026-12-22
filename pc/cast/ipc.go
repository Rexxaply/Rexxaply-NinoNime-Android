package cast

import (
	"bufio"
	"encoding/json"
	"errors"
	"io"
	"sync"
	"time"
)

// ipc = sambungan JSON ke mpv (satu baris = satu pesan).
type ipc struct {
	rw      io.ReadWriteCloser
	wmu     sync.Mutex
	mu      sync.Mutex
	next    int64
	waiting map[int64]chan ipcMsg
	dead    bool
}

type ipcMsg struct {
	Event     string          `json:"event"`
	RequestID int64           `json:"request_id"`
	Error     string          `json:"error"`
	Data      json.RawMessage `json:"data"`
	Name      string          `json:"name"`
	Reason    string          `json:"reason"`
	FileError string          `json:"file_error"`
	EntryID   int64           `json:"playlist_entry_id"`
	Prefix    string          `json:"prefix"`
	Text      string          `json:"text"`
	Args      []string        `json:"args"` // client-message dari skrip tampilan
}

var errIPC = errors.New("pemutar tidak menjawab")

// newIPC menjalankan pembaca; onEvent dipanggil berurutan dari satu goroutine dan tidak boleh memanggil cmd.
func newIPC(rw io.ReadWriteCloser, onEvent func(ipcMsg)) *ipc {
	c := &ipc{rw: rw, waiting: map[int64]chan ipcMsg{}}
	go func() {
		sc := bufio.NewScanner(rw)
		sc.Buffer(make([]byte, 64<<10), 4<<20)
		for sc.Scan() {
			var m ipcMsg
			if json.Unmarshal(sc.Bytes(), &m) != nil {
				continue
			}
			if m.Event != "" {
				onEvent(m)
				continue
			}
			c.mu.Lock()
			ch := c.waiting[m.RequestID]
			delete(c.waiting, m.RequestID)
			c.mu.Unlock()
			if ch != nil {
				ch <- m
			}
		}
		c.mu.Lock()
		c.dead = true
		for id, ch := range c.waiting {
			close(ch)
			delete(c.waiting, id)
		}
		c.mu.Unlock()
	}()
	return c
}

func (c *ipc) cmd(args ...any) (json.RawMessage, error) { return c.send(args) }

// send menerima daftar argumen, atau map bernama ("name": perintahnya) untuk perintah yang urutan argumennya beda antarversi mpv.
func (c *ipc) send(command any) (json.RawMessage, error) {
	ch := make(chan ipcMsg, 1)
	c.mu.Lock()
	if c.dead {
		c.mu.Unlock()
		return nil, errIPC
	}
	c.next++
	id := c.next
	c.waiting[id] = ch
	c.mu.Unlock()
	raw, err := json.Marshal(map[string]any{"command": command, "request_id": id})
	if err != nil {
		return nil, err
	}
	c.wmu.Lock()
	_, err = c.rw.Write(append(raw, '\n'))
	c.wmu.Unlock()
	if err != nil {
		return nil, errIPC
	}
	select {
	case m, ok := <-ch:
		if !ok {
			return nil, errIPC
		}
		if m.Error != "success" {
			return nil, errors.New("mpv: " + m.Error)
		}
		return m.Data, nil
	case <-time.After(5 * time.Second):
		c.mu.Lock()
		delete(c.waiting, id)
		c.mu.Unlock()
		return nil, errIPC
	}
}
