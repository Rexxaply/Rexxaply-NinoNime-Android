//go:build !windows

package main

import (
	"fmt"
	"os"
	"os/signal"
)

func runUI(ui) {
	c := make(chan os.Signal, 1)
	signal.Notify(c, os.Interrupt)
	<-c
}
func notify(s string) { fmt.Fprintln(os.Stderr, s) }
func fatal(s string)  { notify(s); os.Exit(1) }
