package cast

import (
	"strings"
	"testing"
	"time"
)

func TestLoadingScreen(t *testing.T) {
	s := loadingScreen(1280, `Judul {\b1}yang sangat panjang sekali sampai tidak muat di dua baris layar PC sama sekali · Episode 3`, time.Second)
	if strings.Contains(s, `{\b1}yang`) || strings.Count(s, "\n") != 4 || !strings.Contains(s, "…") {
		t.Fatal(s)
	}
	if l := wrap("Psyren · Episode 1", 34, 2); len(l) != 1 || l[0] != "Psyren · Episode 1" {
		t.Fatal(l)
	}
	if !strings.Contains(loadingScreen(1280, "", 13*time.Second), "lambat") {
		t.Fatal("tanpa keterangan saat lambat")
	}
}
