package cast

import (
	"fmt"
	"math"
	"strings"
	"time"
)

const (
	// layar kode menutup sendiri setelah sekian kali ganti (30 menit) supaya PC tidak terbuka untuk dipasangkan tanpa batas
	maxCodes = 10
	fadeTime = 450 * time.Millisecond
)

// OpenPairing menampilkan kode dengan hitung mundur; kode berganti sendiri sampai ada HP yang terhubung atau jendelanya ditutup.
func (a *App) OpenPairing() error {
	if !a.pairing.CompareAndSwap(false, true) {
		return nil // sudah tampil
	}
	if err := a.Player.OpenCode(); err != nil {
		a.pairing.Store(false)
		return err
	}
	go func() {
		defer a.pairing.Store(false)
		defer a.Store.CancelCode()
		for i := 0; i < maxCodes; i++ {
			ttl := a.Store.lifetime()
			code, start := a.Store.NewCode(), time.Now()
			for {
				age := time.Since(start)
				if age >= ttl {
					break
				}
				if !a.Player.DrawCode(func(w float64) string { return codeScreen(w, code, a.Name, age, ttl, a.Store.CodeIs(code)) }) {
					return
				}
				if age < fadeTime || ttl-age < fadeTime {
					time.Sleep(33 * time.Millisecond) // pergantian kode: halus
				} else {
					time.Sleep(200 * time.Millisecond)
				}
			}
		}
		a.Player.HideCode("")
	}()
	return nil
}

// codeScreen menggambar layar kode dalam format ASS (kanvas setinggi 720, lebar w mengikuti layar supaya lingkaran tetap bulat). live = kode masih bisa dipakai.
func codeScreen(w float64, code, pcName string, age, ttl time.Duration, live bool) string {
	left := ttl - age
	show := min(1, float64(age)/float64(fadeTime), float64(left)/float64(fadeTime)) // muncul & hilang di tiap pergantian
	show = show * show * (3 - 2*show)
	slide := 0.0
	if age < fadeTime {
		slide = 26 * (1 - show)
	} else if left < fadeTime {
		slide = -26 * (1 - show)
	}
	accent, digits := "F2B036", "F2B036" // emas
	if left <= 20*time.Second && ttl > 40*time.Second {
		accent, digits = "FF5A5F", "FF5A5F"
	}
	text := code[:3] + " " + code[3:]
	hint := "Masukkan kode ini di HP. Kode berganti sendiri."
	if !live {
		digits, hint = "6B7280", "Terlalu banyak percobaan. Tunggu kode berikutnya."
	}
	secs := int(math.Ceil(left.Seconds()))
	name := strings.NewReplacer("\\", "", "{", "", "}", "").Replace(cleanText(pcName, 60))
	cx, cy := w/2, 480.0
	return strings.Join([]string{
		label(cx, 190, 40, "FFFFFF", 1, true, "NinoNime PC"),
		label(cx, 310+slide, 116, digits, show, true, text),
		ring(cx, cy, 46, 8, 1, "2A3142"),
		ring(cx, cy, 46, 8, float64(left)/float64(ttl), accent),
		label(cx, cy, 25, "FFFFFF", 1, true, fmt.Sprintf("%d:%02d", secs/60, secs%60)),
		label(cx, 570, 29, "D0D0D0", 1, false, hint),
		label(cx, 612, 23, "909090", 1, false, name),
	}, "\n")
}

func assColor(rgb string) string { return "&H" + rgb[4:6] + rgb[2:4] + rgb[0:2] + "&" }

func label(x, y, size float64, rgb string, opacity float64, bold bool, text string) string {
	b := 0
	if bold {
		b = 1
	}
	return fmt.Sprintf(`{\an5\pos(%.1f,%.1f)\fs%.0f\b%d\bord0\shad0\1c%s\alpha&H%02X&}%s`, x, y, size, b, assColor(rgb), int(math.Round(255*(1-opacity))), text)
}

// ring: busur setebal thick yang tersisa sebanyak part (0..1), menyusut searah jarum jam dari atas.
func ring(cx, cy, r, thick, part float64, rgb string) string {
	part = min(max(part, 0), 1)
	n := max(int(math.Ceil(part*90)), 1)
	from := 2 * math.Pi * (1 - part)
	at := func(i int, r float64) string {
		t := from + (2*math.Pi-from)*float64(i)/float64(n) - math.Pi/2
		return fmt.Sprintf("%d %d", int(math.Round((cx+r*math.Cos(t))*8)), int(math.Round((cy+r*math.Sin(t))*8))) // \p4 = koordinat 1/8
	}
	pts := make([]string, 0, 2*n+2)
	for i := 0; i <= n; i++ {
		pts = append(pts, at(i, r))
	}
	for i := n; i >= 0; i-- {
		pts = append(pts, at(i, r-thick))
	}
	return fmt.Sprintf(`{\an7\pos(0,0)\bord0\shad0\1c%s\p4}m %s l %s{\p0}`, assColor(rgb), pts[0], strings.Join(pts[1:], " "))
}
