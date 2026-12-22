//go:build !windows

package main

import (
	"fmt"
	"os"
	"os/signal"
)

var stopUI = make(chan os.Signal, 1)

func runUI(ui) {
	signal.Notify(stopUI, os.Interrupt)
	<-stopUI
}
func quitUI() { stopUI <- os.Interrupt }

func askUpdate(_, next string, _ []string, _, _ bool) bool {
	notify("Update " + next + " tersedia (jalankan dengan -perbarui)")
	return false
}
func showProgress(_ string, _ func() int, _ func(), run func() error) error { return run() }
func notify(s string)                                                       { fmt.Fprintln(os.Stderr, s) }
func fatal(s string)                                                        { notify(s); os.Exit(1) }
