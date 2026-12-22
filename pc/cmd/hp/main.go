// hp = HP tiruan untuk mencoba NinoNime PC sebelum tombol Cast ada di aplikasi Android.
//
//	hp cari
//	hp pasang <kode>
//	hp putar payload.json
//	hp status | jeda | lanjut | geser <detik> | volume <0-100> | stop | lupakan
package main

import (
	"encoding/json"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"strconv"
	"time"

	"ninonime-pc/cast"
)

func check(err error) {
	if err != nil {
		fmt.Fprintln(os.Stderr, "gagal:", err)
		os.Exit(1)
	}
}

func main() {
	if len(os.Args) < 2 {
		fmt.Println("hp cari | pasang <kode> | putar <payload.json> | status | jeda | lanjut | geser <detik> | volume <0-100> | stop | lupakan")
		return
	}
	dir, err := os.UserConfigDir()
	check(err)
	file := filepath.Join(dir, "ninonime-hp-tiruan.json")
	var c cast.Client
	if raw, err := os.ReadFile(file); err == nil {
		_ = json.Unmarshal(raw, &c)
	}
	num := func() float64 {
		if len(os.Args) < 3 {
			check(fmt.Errorf("angkanya belum diisi"))
		}
		v, err := strconv.ParseFloat(os.Args[2], 64)
		check(err)
		return v
	}
	control := func(a string, v float64) {
		var out any
		check(c.Call("POST", "/v1/control", map[string]any{"action": a, "value": v}, &out))
		show(out)
	}
	find := func() []cast.Found {
		var all []cast.Found
		for _, to := range []string{"255.255.255.255", "127.0.0.1"} {
			l, _ := cast.Discover(net.JoinHostPort(to, strconv.Itoa(cast.DiscoverPort)), time.Second)
			all = append(all, l...)
		}
		return all
	}
	switch os.Args[1] {
	case "cari":
		for _, f := range find() {
			fmt.Println(f.Name, f.Host, f.Port, f.ID)
		}
	case "pasang":
		if len(os.Args) < 3 {
			check(fmt.Errorf("kodenya belum diisi"))
		}
		l := find()
		if len(l) == 0 {
			check(fmt.Errorf("PC tidak ditemukan"))
		}
		c = cast.Client{Addr: net.JoinHostPort(l[0].Host, strconv.Itoa(l[0].Port))}
		check(c.Pair(os.Args[2], "HP tiruan"))
		raw, _ := json.Marshal(c)
		check(os.WriteFile(file, raw, 0o600))
		fmt.Println("terhubung ke", l[0].Name)
	case "putar":
		if len(os.Args) < 3 {
			check(fmt.Errorf("berkas payload belum diisi"))
		}
		raw, err := os.ReadFile(os.Args[2])
		check(err)
		var p cast.Payload
		check(json.Unmarshal(raw, &p))
		check(c.Call("POST", "/v1/play", p, nil))
	case "status":
		var s cast.State
		check(c.Call("GET", "/v1/status", nil, &s))
		show(s)
	case "jeda":
		control("pause", 0)
	case "lanjut":
		control("resume", 0)
	case "geser":
		control("seek", num()*1000)
	case "volume":
		control("volume", num())
	case "stop":
		control("stop", 0)
	case "lupakan":
		check(c.Call("DELETE", "/v1/pair", nil, nil))
		_ = os.Remove(file)
	}
}

func show(v any) { raw, _ := json.MarshalIndent(v, "", "  "); fmt.Println(string(raw)) }
