package cast

import (
	"fmt"
	"math"
	"strings"
	"time"
)

const loadingLayer = 8

// showLoading menggambar layar tunggu: judul + lingkaran berputar sampai gambar pertama, lalu lingkaran saja saat video tersendat.
func (p *Player) showLoading(c *ipc, castID int64, title string) {
	start, drawn := time.Now(), false
	var slow time.Time // sejak kapan tersendat
	w := 1280.0
	for n := 0; ; n++ {
		if n%10 == 0 {
			w = p.width(c) // jendela bisa baru selesai membesar setelah gambar pertama layar tunggu
		}
		p.mu.Lock()
		alive := p.c == c && p.st.CastID == castID && p.st.State != "error" && p.st.State != "ended" && p.st.State != "closed" && p.st.State != "idle"
		started, stuck := p.started, p.cacheing && !p.paused
		p.mu.Unlock()
		if !stuck {
			slow = time.Time{}
		} else if slow.IsZero() {
			slow = time.Now()
		}
		ass := ""
		switch {
		case !alive:
		case !started:
			ass = loadingScreen(w, title, time.Since(start))
		case !slow.IsZero() && time.Since(slow) > 700*time.Millisecond:
			ass = spinner(w/2, 360, 34, 7, time.Since(start))
		}
		if ass != "" {
			drawn = true
			if _, err := c.cmd("osd-overlay", loadingLayer, "ass-events", ass, int(w), 720); err != nil {
				return
			}
		} else if drawn {
			drawn = false
			_, _ = c.cmd("osd-overlay", loadingLayer, "none", "")
		}
		if !alive {
			return
		}
		if drawn {
			time.Sleep(33 * time.Millisecond)
		} else {
			time.Sleep(200 * time.Millisecond)
		}
	}
}

// spinner: busur yang berputar sambil memanjang dan memendek.
func spinner(cx, cy, r, thick float64, t time.Duration) string {
	s := t.Seconds()
	turn := math.Mod(s*0.9, 1)
	size := 0.22 + 0.16*math.Sin(s*2.6)
	return arc(cx, cy, r, thick, 0, 1, "2A3142") + "\n" + arc(cx, cy, r, thick, turn, size, "E0242B")
}

func loadingScreen(w float64, title string, t time.Duration) string {
	show := min(1, t.Seconds()/0.35)
	lines := wrap(title, 34, 2)
	out := []string{spinner(w/2, 300, 40, 7, t)}
	y := 410.0
	for _, l := range lines {
		out = append(out, label(w/2, y, 44, "FFFFFF", show, true, l))
		y += 52
	}
	hint := "Menyiapkan video…"
	if t > 12*time.Second {
		hint = "Server video lambat menjawab, masih dicoba…"
	}
	return strings.Join(append(out, label(w/2, y+8, 26, "909090", show, false, hint)), "\n")
}

// wrap memotong judul menjadi paling banyak n baris selebar kira-kira width huruf.
func wrap(s string, width, n int) []string {
	s = assText(s)
	var out []string
	line := ""
	for _, word := range strings.Fields(s) {
		if line != "" && len([]rune(line))+1+len([]rune(word)) > width {
			out = append(out, line)
			line = ""
		}
		if line != "" {
			line += " "
		}
		line += word
	}
	if line != "" {
		out = append(out, line)
	}
	if len(out) > n {
		out = out[:n]
		out[n-1] += "…"
	}
	return out
}

func assText(s string) string {
	return strings.NewReplacer("\\", "", "{", "", "}", "").Replace(cleanText(s, 200))
}

// arc: busur setebal thick mulai dari putaran from (0 = atas) sepanjang part (0..1), searah jarum jam.
func arc(cx, cy, r, thick, from, part float64, rgb string) string {
	part = min(max(part, 0), 1)
	n := max(int(math.Ceil(part*90)), 1)
	at := func(i int, r float64) string {
		t := 2*math.Pi*(from+part*float64(i)/float64(n)) - math.Pi/2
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
