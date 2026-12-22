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

func focusWindow(uintptr) {}
