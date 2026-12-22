package main

import (
	"errors"
	"testing"
	"time"

	"ninonime-pc/update"
)

func TestSchedule(t *testing.T) {
	now := time.Date(2026, 12, 23, 8, 0, 0, 0, time.UTC)
	var busy, offline bool
	var info *update.Info
	checks, offers := 0, 0
	x := &updates{}
	s := schedule{
		busy: func() bool { return busy },
		check: func() (*update.Info, error) {
			checks++
			if offline {
				return nil, errors.New("tanpa internet")
			}
			return info, nil
		},
		offer: func(i *update.Info, at time.Time) {
			if x.due(i.Version, at) {
				offers++
				x.later, x.laterAt = i.Version, at // selalu dijawab "Nanti"
			}
		},
	}
	run := func(d time.Duration) (int, int) {
		checks, offers = 0, 0
		for end := now.Add(d); now.Before(end); now = now.Add(5 * time.Second) {
			s.step(now)
		}
		return checks, offers
	}
	is := func(what string, c, o, wantChecks, wantOffers int) {
		t.Helper()
		if c != wantChecks || o != wantOffers {
			t.Errorf("%s: %d cek %d tawaran, seharusnya %d dan %d", what, c, o, wantChecks, wantOffers)
		}
	}

	offline = true
	c, o := run(3 * time.Minute)
	is("internet belum tersambung", c, o, 3, 0)
	offline = false
	c, o = run(time.Hour)
	is("tidak ada versi baru", c, o, 4, 0)
	info = &update.Info{Version: "0.2"}
	c, o = run(15 * time.Minute)
	is("versi baru terbit", c, o, 1, 1)
	_, o = run(3 * time.Hour)
	is("ditunda", 0, o, 0, 0)
	_, o = run(time.Hour + 15*time.Minute)
	is("diingatkan lagi", 0, o, 0, 1)

	busy, info = true, &update.Info{Version: "0.3"}
	c, o = run(time.Hour)
	is("sedang menonton", c, o, 0, 0)
	busy = false
	c, o = run(20 * time.Second)
	is("jeda antar-episode", c, o, 0, 0)
	busy = true
	run(time.Minute)
	busy = false
	c, o = run(time.Minute)
	is("selesai menonton, versi lebih baru langsung ditawarkan", c, o, 1, 1)

	info = &update.Info{Version: "0.4"}
	now = now.Add(-48 * time.Hour)
	c, o = run(time.Minute)
	is("jam PC dimundurkan", c, o, 1, 1)
	now = now.Add(9 * time.Hour)
	c, _ = run(5 * time.Second)
	is("laptop bangun dari tidur", c, 0, 1, 0)
}
