//go:build !windows

package cast

import (
	"io"
	"net"
	"os"
	"os/exec"
	"path/filepath"
)

func pipeName(id string) string { return filepath.Join(os.TempDir(), "ninonime-mpv-"+id) }

func dialPipe(name string) (io.ReadWriteCloser, error) { return net.Dial("unix", name) }

func hideConsole(*exec.Cmd) {}

func focusWindow(uintptr) bool { return true }

func cursorOver(uintptr) ([2]int32, bool) { return [2]int32{}, false }

func nudgeCursor([2]int32) {}
