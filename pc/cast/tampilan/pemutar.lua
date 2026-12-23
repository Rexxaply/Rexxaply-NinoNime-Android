-- Tampilan pemutar NinoNime PC, menggantikan kontrol bawaan mpv. Warna, ikon, dan susunannya mengikuti pemutar di HP.
-- A (ikon dan logo, lihat ikon.lua) disisipkan di atas berkas ini oleh tampilan.go.
--
-- Kunci jendela: gembok di kanan atas, hanya saat videonya dalam jendela. Terkunci = tinggal gambar video: tanpa bilah judul dan kontrol,
-- dan tidak bisa masuk layar penuh sampai kuncinya dibuka. Jendelanya tetap bisa digeser, dan tetap terkunci saat ganti episode.

-- Sematan: jendela selalu di atas aplikasi lain, juga saat terkunci; di layar penuh tidak berpengaruh. Bertahan saat ganti episode.

-- Tertanam (--script-opts=ninonime-tanam=ya): skrip yang sama dipakai di dalam jendela aplikasi NinoNime PC. Layar penuh, sematan, panel,
-- dan tombol kembali milik jendela aplikasinya, jadi di sini hanya diminta lewat pesan "ninonime-app"; keadaannya dibaca dari user-data/ninonime/*.

local HOST = mp.get_opt("ninonime-tanam") == "ya"
local HIDE = 2.5      -- detik diam sebelum kontrol hilang
local MOVE = 3        -- geseran lebih kecil diabaikan: kursor memang digeser satu titik saat Cast mulai (quietCursor)
local STEP = 5        -- detik mundur/maju, sama dengan di HP
local RED, REDT, GOLD, TX, MU, BG, S1, LINE = "E0242B", "FF6B70", "F2B33D", "F2F4F8", "A3ACBD", "0B1018", "141B27", "273244"
local WHITE, BLACK = "FFFFFF", "000000"
local SPEEDS = { 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2 }
local SECTION = "ninonime"

local min, max, floor = math.min, math.max, math.floor
local function clamp(v, a, b) return max(a, min(b, v)) end

local V = {}                                -- nilai properti mpv terakhir
local bw, bh, u, W, H = 0, 0, 1, 0, 0       -- ukuran jendela (piksel), skala, dan ukuran kanvas dalam satuan desain
local mx, my, ax, ay = -1, -1, nil, nil     -- mouse (piksel); ax, ay = tempatnya saat kontrol terakhir hilang
local show, fade, hovered = false, 0, false -- kontrol diminta tampil · kepekatannya sekarang 0..1
local locked, drag, menu, press = false, nil, nil, nil
local pinned = false
local zones, out = {}, {}
local toast, pulse                          -- pesan kecil di atas · kedipan putar/jeda di tengah
local peek = 0                              -- bilah waktu saja (maju/mundur dari papan ketik atau HP) sampai waktu ini
local layer = mp.create_osd_overlay("ass-events")
layer.z = 50

-- ------------------------------------------------------------------ gambar

local function bgr(c) return c:sub(5, 6) .. c:sub(3, 4) .. c:sub(1, 2) end
local function alpha(o) return string.format("%02X", floor(255 * (1 - clamp(o, 0, 1)) + .5)) end
local function add(s) out[#out + 1] = s end

-- bentuk dari angka dalam satuan desain; sx/sy membesarkan bentuk siap pakai (ikon)
local function shape(path, color, o, x, y, k, extra)
    if o <= .004 then return end
    k = (k or 1) * u * 100
    add(string.format("{\\an7\\pos(%.1f,%.1f)\\bord0\\shad0\\fscx%.2f\\fscy%.2f\\1c&H%s&\\1a&H%s&%s\\p1}%s{\\p0}",
        (x or 0) * u, (y or 0) * u, k, k, bgr(color), alpha(o), extra or "", path))
end

local function rect(x, y, w, h, color, o, r, extra)
    if w <= 0 or h <= 0 then return end
    r = min(r or 0, w / 2, h / 2)
    local path
    if r <= 0 then path = string.format("m 0 0 l %.2f 0 l %.2f %.2f l 0 %.2f", w, w, h, h)
    else
        local c = r * .4477
        path = string.format("m %.2f 0 l %.2f 0 b %.2f 0 %.2f %.2f %.2f %.2f l %.2f %.2f b %.2f %.2f %.2f %.2f %.2f %.2f l %.2f %.2f b %.2f %.2f 0 %.2f 0 %.2f l 0 %.2f b 0 %.2f %.2f 0 %.2f 0",
            r, w - r, w - c, w, c, w, r, w, h - r, w, h - c, w - c, h, w - r, h, r, h, c, h, h - c, h - r, r, c, c, r)
    end
    shape(path, color, o, x, y, 1, extra)
end

local function circle(cx, cy, r, color, o) rect(cx - r, cy - r, 2 * r, 2 * r, color, o, r) end

local function icon(name, cx, cy, size, color, o, flip)
    local k = size / 24
    -- flip: dicerminkan lewat putaran sumbu tegak di titik tengahnya
    shape(A.ikon[name], color, o, cx - size / 2, cy - size / 2, k, flip and string.format("\\org(%.1f,%.1f)\\fry180", cx * u, cy * u) or "")
end

local function clean(s) return (tostring(s):gsub("[\r\n]", " "):gsub("\\", "\\\226\129\160"):gsub("{", "\\{")) end

-- an = letak titik acuan (4 kiri-tengah, 5 tengah, 6 kanan-tengah)
local function text(s, x, y, size, color, o, an, bold, extra)
    if o <= .004 then return end
    add(string.format("{\\an%d\\pos(%.1f,%.1f)\\fnPlus Jakarta Sans\\fs%.1f\\b%d\\bord0\\shad0\\q2\\1c&H%s&\\1a&H%s&%s}%s",
        an, x * u, y * u, size * u * 1.26, bold and 1 or 0, bgr(color), alpha(o), extra or "", s))
end

-- lebar kira-kira; huruf Asia selebar tingginya
local function width(s, size)
    local n = 0
    for c in s:gmatch("[%z\1-\127\194-\244][\128-\191]*") do n = n + (#c >= 3 and 1 or c:match("[%sil.,:;'|!%(%)·]") and .3 or c:match("[%umw]") and .74 or .57) end
    return n * size
end

local function fit(s, size, room)
    if width(s, size) <= room then return s end
    local keep, w = {}, size * .6
    for c in s:gmatch("[%z\1-\127\194-\244][\128-\191]*") do
        w = w + width(c, size)
        if w > room then break end
        keep[#keep + 1] = c
    end
    return (table.concat(keep):gsub("%s+$", "")) .. "…"
end

local function clock(t)
    t = floor(max(t or 0, 0))
    local h, m, s = floor(t / 3600), floor(t % 3600 / 60), t % 60
    return h > 0 and string.format("%d:%02d:%02d", h, m, s) or string.format("%02d:%02d", m, s)
end

-- gelap yang memudar ke arah video, supaya tulisan terbaca di gambar terang
local function shade(top, height, strength, o)
    local n, px = 32, floor(height * u)
    for i = 0, n - 1 do
        -- tepi tiap lapis tepat di piksel utuh; kalau tidak, sambungannya terlihat sebagai garis
        local a, b = floor(px * i / n), floor(px * (i + 1) / n)
        rect(0, (top and a or bh - b) / u, W, (b - a) / u, BLACK, strength * (1 - (i + .5) / n) ^ 1.6 * o)
    end
end

-- ------------------------------------------------------------------ keadaan

local function has() return V["time-pos"] ~= nil and (V["duration"] or 0) > 0 end
local function tracks(kind)
    local l = {}
    for _, t in ipairs(V["track-list"] or {}) do if t.type == kind then l[#l + 1] = t end end
    return l
end
local function name(t, i, word) return t.title or t.lang and t.lang:upper() or word .. " " .. i end
local function speed(v) return (string.format("%.2f", v or 1):gsub("0+$", ""):gsub("%.$", "")) .. "x" end
local function seekable() return V["seekable"] ~= false and has() end

local wake -- maju: meminta gambar ulang
local function say(s, ic, bar) toast = { s = s, icon = ic, bar = bar, till = mp.get_time() + 1.4 }; wake() end

local function host(...) mp.commandv("script-message", "ninonime-app", ...) end

local function fullscreen(on)
    if HOST then host("penuh"); return end
    if locked and on then return end
    mp.set_property_bool("fullscreen", on)
end

-- Daftar episode dari HP. PC hanya meminta; HP yang mencari dan mengirim videonya (lihat awaitEpisode di player.go).
local function episodes()
    local e = V["user-data/ninonime/episode"]
    return e and e.items or {}, e and e.now or 0
end
local function following()
    local items, now = episodes()
    for i, e in ipairs(items) do if e.code == now then return items[i + 1] end end
end
local function ask(e) if e and has() then mp.commandv("script-message", "ninonime-episode", string.format("%d", e.code)) end end
-- input-default-bindings=no (tertanam) ikut mematikan tombol skrip yang tidak dipaksa
local bind = HOST and mp.add_forced_key_binding or mp.add_key_binding
for i, key in ipairs({ "N", ">", "NEXT", HOST and "n" or nil }) do bind(key, "lanjut" .. i, function() ask(following()) end) end

local function choose(kind)
    if menu and menu.kind == kind then menu = nil; return end
    local l = { kind = kind, items = {}, top = 0 }
    if kind == "episode" then
        local items, now = episodes()
        l.grid, l.cols, l.seasons = true, 7, {}
        local seen = {}
        for _, e in ipairs(items) do
            local s = e.season or 0
            if not seen[s] then seen[s] = true; l.seasons[#l.seasons + 1] = s end
            if e.code == now then l.now = s end
        end
        -- satu season sekaligus; dibuka di season yang sedang diputar
        l.pick = function(season)
            l.season, l.items, l.top, l.at = season, {}, 0, nil
            for _, e in ipairs(items) do if (e.season or 0) == season then
                l.items[#l.items + 1] = { label = season > 0 and tostring(e.no) or e.label, on = e.code == now, fn = function() if e.code ~= now then ask(e) end end }
                if e.code == now then l.at = #l.items end
            end end
        end
        l.pick(l.now or l.seasons[1])
        menu = l
        return
    end
    local function item(label, on, fn) l.items[#l.items + 1] = { label = label, on = on, fn = fn } end
    if kind == "cc" then
        l.title = "Subtitle"
        local seen = V["sub-visibility"] ~= false
        local any = false
        for i, t in ipairs(tracks("sub")) do
            any = any or t.selected and seen
            item(name(t, i, "Subtitle"), t.selected and seen, function() if HOST then host("subtitle", "hidup") end; mp.set_property_number("sid", t.id); mp.set_property_bool("sub-visibility", true) end)
        end
        table.insert(l.items, 1, { label = "Mati", on = not any, fn = function() if HOST then host("subtitle", "mati") end; mp.set_property("sid", "no") end })
    elseif kind == "audio" then
        l.title = "Audio"
        for i, t in ipairs(tracks("audio")) do item(name(t, i, "Audio"), t.selected, function() mp.set_property_number("aid", t.id) end) end
    else
        l.title = "Kecepatan"
        for _, v in ipairs(SPEEDS) do item(v == 1 and "Normal" or speed(v), math.abs((V["speed"] or 1) - v) < .01, function() mp.set_property_number("speed", v) end) end
    end
    menu = l
end

-- ------------------------------------------------------------------ susunan

local function inside(z) return mx >= z.x * u and mx < (z.x + z.w) * u and my >= z.y * u and my < (z.y + z.h) * u end
local function zone(id, x, y, w, h, fn, more)
    local z = more or {}
    z.id, z.x, z.y, z.w, z.h, z.fn = id, x, y, w, h, fn
    zones[#zones + 1] = z
    z.hot = inside(z) and not (menu and id:sub(1, 4) ~= "menu") or press ~= nil and press.id == id
    return z.hot
end

local function button(id, ic, cx, cy, size, o, fn, color)
    local hot = zone(id, cx - size / 2, cy - size / 2, size, size, fn)
    if hot then circle(cx, cy, size / 2, WHITE, .16 * o) end
    icon(ic, cx, cy, size * .55, color or WHITE, o)
end

local function resize()
    bw, bh = mp.get_osd_size()
    if not bw or bw <= 0 or bh <= 0 then return false end
    local dpi = V["display-hidpi-scale"] or 1
    u = clamp(min(bw / 1280, bh / 720), .72 * dpi, 2.6 * max(dpi, 1))
    u = min(u, bw / 300, bh / 170)      -- jendela sangat kecil: ikut mengecil
    if W ~= bw / u or H ~= bh / u then
        W, H = bw / u, bh / u
        mp.set_property_number("user-data/ninonime/skala", u)      -- dipakai uji untuk mengeklik tombol
    end
    return true
end

local function corner(o)
    local size, cx, cy = 44, W - 40, 38
    if V["fullscreen"] then
        if HOST then return end
        button("tutup", "x", cx, cy, size, o, function() mp.command("quit") end)
        return
    end
    local tip
    local function tile(id, ic, on, label)
        local hot = zone(id, cx - size / 2, cy - size / 2, size, size, function() if HOST then host(id) else mp.commandv("script-message-to", mp.get_script_name(), id) end end)
        rect(cx - size / 2, cy - size / 2, size, size, hot and LINE or BG, (hot and .92 or .62) * o, 13)
        icon(ic, cx, cy, 23, on and GOLD or WHITE, o)
        if hot then tip = label end
        cx = cx - size - 8
    end
    if HOST then
        local wide = V["user-data/ninonime/panel"]
        tile("panel", "list", wide, wide and "Sembunyikan daftar" or "Tampilkan daftar")
    else tile("kunci", locked and "lock" or "unlock", locked, locked and "Buka kunci" or "Kunci jendela") end
    if not locked then tile("semat", "pin", pinned, pinned and "Lepas sematan" or "Selalu di atas") end
    if tip and W > 420 then text(tip, cx + size / 2 - 4, cy, 15, WHITE, o, 6, true, "\\bord" .. string.format("%.1f", 1.4 * u) .. "\\3c&H" .. bgr(BG) .. "&\\3a&H" .. alpha(.8 * o) .. "&") end
end

local function header(o)
    if not has() then return end      -- layar tunggu sudah menulis judulnya di tengah
    local x, room = 28, W - 28 - (V["fullscreen"] and 90 or 142)
    if HOST then
        button("kembali", "back", x + 14, 38, 44, o, function() host("kembali") end)
        x, room = x + 48, room - 48
    elseif W > 560 then
        for _, p in ipairs(A.logo) do shape(p[2], p[1], o, x, 21, .4) end
        x, room = x + 54, room - 54
    end
    local title = V["media-title"] or ""
    local head, ep = title:match("^(.*) · ([^·]+)$")
    if head and H > 300 then
        text(clean(fit(head, 19, room - 60)), x, 29, 19, WHITE, o, 4, true)
        text(clean(fit(ep, 14, room)), x, 51, 14, GOLD, o, 4, true)
    else
        text(clean(fit(title, 18, room - 60)), x, 38, 18, WHITE, o, 4, true)
    end
end

local function centre(o)
    if not has() or V["paused-for-cache"] or V["seeking"] then return end   -- lingkaran tunggu menempati tengah layar
    local cx, cy = W / 2, H / 2
    local r = H < 330 and 26 or 38
    if W > 420 and seekable() then
        for _, d in ipairs({ -1, 1 }) do
            local bx = cx + d * (r + 58)
            local hot = zone(d < 0 and "mundur" or "maju", bx - 29, cy - 29, 58, 58, function() mp.commandv("seek", d * STEP, "relative+exact") end)
            if hot then circle(bx, cy, 29, WHITE, .14 * o) end
            icon("rew", bx, cy, 36, WHITE, o, d > 0)
            text(tostring(STEP), bx, cy + 1, 11.5, WHITE, o, 5, true)
        end
    end
    local hot = zone("putar", cx - r, cy - r, 2 * r, 2 * r, function() mp.command("cycle pause") end)
    circle(cx, cy, r, hot and RED or WHITE, (hot and .95 or .2) * o)
    icon(V["pause"] and "play" or "pause", cx, cy, r * .9, WHITE, o)
end

-- busur berputar saat videonya tersendat; di Cast digambar oleh aplikasinya (muat.go)
local slow
local function spinner(now)
    if not HOST then return end
    if not (has() and (V["paused-for-cache"] or V["seeking"]) and not V["pause"]) then slow = nil; return end
    slow = slow or now
    if now - slow < .5 then return end
    local r, cx, cy = H < 330 and 22 or 32, W / 2, H / 2
    local from, part = now * .9 % 1, .24 + .14 * math.sin(now * 2.6)
    local pts, n = {}, 40
    for i = 0, n do local t = 2 * math.pi * (from + part * i / n); pts[#pts + 1] = string.format("%.2f %.2f", cx + r * math.sin(t), cy - r * math.cos(t)) end
    for i = n, 0, -1 do local t = 2 * math.pi * (from + part * i / n); pts[#pts + 1] = string.format("%.2f %.2f", cx + (r - 6) * math.sin(t), cy - (r - 6) * math.cos(t)) end
    circle(cx, cy, r + 14, BG, .55)
    shape("m " .. pts[1] .. " l " .. table.concat(pts, " ", 2), RED, 1)
end

-- "Lewati Intro" / "Lewati Ending": tulisannya dari aplikasi, tampil juga saat kontrolnya hilang
local function skip(o)
    local label = V["user-data/ninonime/lewati"]
    if not HOST or not label or label == "" or not has() or menu then return end
    local w = width(label, 15) + 66
    local x, y = W - 28 - w, H - 74 - 62 * o
    local hot = zone("lewati", x, y, w, 42, function() host("lewati") end)
    rect(x - 1, y - 1, w + 2, 44, WHITE, .16, 22)
    rect(x, y, w, 42, hot and RED or S1, hot and 1 or .92, 21)
    text(clean(label), x + 20, y + 21, 15, WHITE, 1, 4, true)
    icon("next", x + w - 27, y + 21, 19, WHITE, 1)
end

-- bilah waktu; full = dengan pegangan dan bisa digeser
local function timeline(y, o, full)
    local dur, pos = V["duration"], V["time-pos"]
    local lw = dur >= 3600 and 62 or 46
    local x0, x1 = 28 + lw + 8, W - 28 - lw - 8
    local w = x1 - x0
    local hot = full and seekable() and zone("waktu", x0 - 8, y - 14, w + 16, 28, nil, {
        slide = function(done)
            local f = clamp((mx / u - x0) / w, 0, 1)
            drag = { f = f }
            if done then mp.commandv("seek", f * dur, "absolute+exact"); V["time-pos"], drag = f * dur, nil end
        end })
    local f = drag and drag.f or clamp(pos / dur, 0, 1)
    local h = hot and 7 or 4.5
    rect(x0, y - h / 2, w, h, WHITE, .24 * o, h / 2)
    local ahead = clamp((V["demuxer-cache-time"] or 0) / dur, 0, 1)
    if ahead > f then rect(x0, y - h / 2, w * ahead, h, WHITE, .34 * o, h / 2) end
    if f > 0 then rect(x0, y - h / 2, max(w * f, h), h, RED, o, h / 2) end
    if full then
        if hot then circle(x0 + w * f, y, 13, RED, .3 * o) end
        circle(x0 + w * f, y, 7.5, RED, o)
    end
    text(clock(f * dur), 28, y, 14, WHITE, o, 4, true)
    text(clock(dur), W - 28, y, 14, "DCE0E8", o, 6, false)
    if hot and not (menu and not drag) then
        local p = clamp((mx / u - x0) / w, 0, 1)
        local s = clock(p * dur)
        local bwid = width(s, 14) + 24
        local cx = clamp(x0 + w * p, 28 + bwid / 2, W - 28 - bwid / 2)
        rect(cx - bwid / 2, y - 47, bwid, 28, S1, .95 * o, 14)
        text(s, cx, y - 33, 14, WHITE, o, 5, true)
    end
end

local function footer(o)
    local y = H - 34
    if not has() then return end
    timeline(H - 74, o, true)
    local x = 44
    local vol, mute = V["volume"] or 100, V["mute"]
    button("suara", (mute or vol <= 0) and "mute" or "vol", x, y, 38, o, function() mp.command("cycle mute") end)
    if W > 640 then
        local x0, w = x + 28, 92
        local hot = zone("volume", x0 - 6, y - 14, w + 12, 28, nil, {
            slide = function() mp.set_property_number("volume", floor(100 * clamp((mx / u - x0) / w, 0, 1) + .5)); if V["mute"] then mp.set_property_bool("mute", false) end end })
        local f = mute and 0 or clamp(vol / 100, 0, 1)
        rect(x0, y - 2, w, 4, WHITE, .24 * o, 2)
        rect(x0, y - 2, w * f, 4, GOLD, o, 2)
        circle(x0 + w * f, y, hot and 7 or 5.5, GOLD, o)
    end
    x = W - 44
    button("penuh", V["fullscreen"] and "unfull" or "full", x, y, 38, o, function() fullscreen(not V["fullscreen"]) end)
    local function pick(kind, ic, on)
        x = x - 46
        button(kind, ic, x, y, 38, o, function() choose(kind) end, on and GOLD or WHITE)
        if menu and menu.kind == kind then menu.x = x end
    end
    if W > 420 then
        if #tracks("sub") > 0 then
            local on = false
            for _, t in ipairs(tracks("sub")) do on = on or t.selected and V["sub-visibility"] ~= false end
            pick("cc", "cc", on)
        end
        if #tracks("audio") > 1 then pick("audio", "audio") end
        local s = speed(V["speed"])
        local w = width(s, 14) + 50
        x = x - 23 - w - 6
        local hot = zone("speed", x, y - 16, w, 32, function() choose("speed") end)
        rect(x, y - 16, w, 32, WHITE, (hot and .3 or .18) * o, 16)
        icon("speed", x + 20, y, 18, WHITE, o)
        text(s, x + 34, y, 14, WHITE, o, 4, true)
        if menu and menu.kind == "speed" then menu.x = x + w / 2 end
        local nxt = following()
        if nxt then
            local label = W > 760 and (tonumber(nxt.label) and "Ep " .. nxt.label or nxt.label) or nil
            w = label and width(label, 14) + 54 or 44
            x = x - w - 10
            hot = zone("lanjut", x, y - 16, w, 32, function() ask(nxt) end)
            rect(x, y - 16, w, 32, hot and RED or WHITE, (hot and .95 or .18) * o, 16)
            icon("next", x + 22, y, 18, WHITE, o)
            if label then text(clean(label), x + 37, y, 14, WHITE, o, 4, true) end
        end
        -- tertanam: daftarnya sudah terlihat di panel samping
        if #episodes() > 1 and not (HOST and V["user-data/ninonime/panel"] and not V["fullscreen"]) then x = x + 17; pick("episode", "list", menu and menu.kind == "episode") end
    end
end

-- kotak-kotak nomor episode; daftar panjang digulir roda mouse atau lewat bilah di kanannya
local function grid(o)
    local cols, gap, row, w = menu.cols, 6, 40, 420
    local total = math.ceil(#menu.items / cols)
    local tabs = #menu.seasons > 1 and menu.seasons or {}
    local across = #tabs <= 4 and 4 or 7                  -- "Season 2" selama muat, selebihnya "S12"
    local head = math.ceil(#tabs / across) * 38
    local rows = min(total, max(floor((H - 200 - head) / row), 2), 8)
    if menu.at then menu.top, menu.at = math.ceil(menu.at / cols) - math.ceil(rows / 2), nil end     -- dibuka di episode yang sedang diputar
    menu.top = clamp(menu.top, 0, total - rows)
    local h = rows * row + 56 + head
    local x, y = clamp(menu.x - w / 2, 16, W - w - 16), H - 100 - h
    local bar = total > rows and 14 or 0
    local cell = (w - 32 - bar - gap * (cols - 1)) / cols
    zone("menu", x, y, w, h, function() end)
    rect(x - 1, y - 1, w + 2, h + 2, LINE, o, 19)
    rect(x, y, w, h, S1, .98 * o, 18)
    text(menu.season > 0 and #tabs == 0 and "Season " .. menu.season or "Episode", x + 18, y + 24, 14, TX, o, 4, true)
    text(#menu.items .. " episode", x + w - 18, y + 24, 12.5, MU, o, 6, false)
    local tab = (w - 32 - 6 * (across - 1)) / across
    for i, s in ipairs(tabs) do
        local tx, ty = x + 16 + ((i - 1) % across) * (tab + 6), y + 42 + floor((i - 1) / across) * 38
        local on = s == menu.season
        local hot = zone("menuseason" .. i, tx, ty, tab, 32, function() menu.pick(s) end)
        rect(tx, ty, tab, 32, on and GOLD or WHITE, (on and .2 or hot and .16 or .05) * o, 16)
        text(s == 0 and "Lainnya" or (across == 4 and "Season " or "S") .. s, tx + tab / 2, ty + 16, 13, on and GOLD or TX, o, 5, on)
    end
    y = y + head
    for i = menu.top * cols + 1, min(#menu.items, (menu.top + rows) * cols) do
        local it, n = menu.items[i], i - 1 - menu.top * cols
        local cx, cy = x + 16 + (n % cols) * (cell + gap), y + 44 + floor(n / cols) * row
        local hot = zone("menu" .. i, cx, cy, cell, row - gap, function() it.fn(); menu = nil end)
        rect(cx, cy, cell, row - gap, it.on and RED or WHITE, (it.on and 1 or hot and .2 or .07) * o, 10)
        text(clean(it.label), cx + cell / 2, cy + (row - gap) / 2, 14, it.on and WHITE or TX, o, 5, it.on or hot)
    end
    if bar > 0 then
        local ty, th = y + 44, rows * row - gap
        local size = max(th * rows / total, 26)
        local hot = zone("menubilah", x + w - 26, ty, 24, th, nil, {
            slide = function() if menu then menu.top = floor(clamp((my / u - ty - size / 2) / (th - size), 0, 1) * (total - rows) + .5) end end })
        rect(x + w - 16, ty, 5, th, WHITE, .07 * o, 2.5)
        rect(x + w - 16, ty + (th - size) * menu.top / (total - rows), 5, size, WHITE, (hot and .6 or .32) * o, 2.5)
    end
end

local function panel(o)
    if not menu or not menu.x then return end
    if menu.grid then return grid(o) end
    local row, w = 38, 230
    local rows = min(#menu.items, max(floor((H - 200) / row), 2))
    menu.top = clamp(menu.top, 0, #menu.items - rows)
    local h = rows * row + 50
    local x, y = clamp(menu.x - w / 2, 16, W - w - 16), H - 100 - h
    zone("menu", x, y, w, h, function() end)
    rect(x - 1, y - 1, w + 2, h + 2, LINE, o, 19)
    rect(x, y, w, h, S1, .98 * o, 18)
    text(menu.title, x + 18, y + 23, 13, MU, o, 4, true)
    for i = 1, rows do
        local it = menu.items[i + menu.top]
        local ry = y + 40 + (i - 1) * row
        local hot = zone("menu" .. i, x + 8, ry, w - 16, row - 2, function() it.fn(); menu = nil end)
        if it.on then rect(x + 8, ry, w - 16, row - 2, RED, .2 * o, 11) elseif hot then rect(x + 8, ry, w - 16, row - 2, WHITE, .09 * o, 11) end
        text(clean(fit(it.label, 14.5, w - 76)), x + 20, ry + row / 2 - 1, 14.5, it.on and REDT or TX, o, 4, it.on)
        if it.on then icon("check", x + w - 28, ry + row / 2 - 1, 17, REDT, o) end
    end
    if #menu.items > rows then
        local track = rows * row - 8
        rect(x + w - 6, y + 42 + track * menu.top / #menu.items, 3, track * rows / #menu.items, WHITE, .3 * o, 1.5)
    end
end

local function bubble(now)
    if not toast then return end
    local left = toast.till - now
    if left <= 0 then toast = nil; return end
    local o = min(1, left / .2)
    local s = fit(toast.s, 15, W - 120)
    local w = width(s, 15) + 36 + (toast.icon and 28 or 0) + (toast.bar and 112 or 0)
    local x, y = (W - w) / 2, H < 330 and 14 or 78
    rect(x, y, w, 40, BG, .84 * o, 20)
    x = x + 18
    if toast.icon then icon(toast.icon, x + 9, y + 20, 20, WHITE, o); x = x + 28 end
    if toast.bar then
        rect(x, y + 18, 100, 4, WHITE, .26 * o, 2)
        rect(x, y + 18, 100 * toast.bar, 4, GOLD, o, 2)
        x = x + 112
    end
    if toast.icon or toast.bar then text(clean(s), x, y + 20, 15, WHITE, o, 4, true)
    else text(clean(s), W / 2, y + 20, 15, WHITE, o, 5, true) end
end

-- ------------------------------------------------------------------ gambar ulang

local input, raised = false, false
local function render()
    local now = mp.get_time()
    zones, out = {}, {}
    if not resize() then return end
    local o = fade
    if o > 0 then
        if locked then corner(o)
        else
            shade(true, 150, .72, o); shade(false, 210, .8, o)
            header(o); corner(o); centre(o); footer(o); panel(o)
        end
    elseif not locked and has() and now < peek then
        local p = min(1, (peek - now) / .2)
        shade(false, 110, .7, p)
        timeline(H - 34, p, false)
    end
    if pulse and not locked and o < .5 then
        local t = (now - pulse.at) / .55
        if t < 1 then
            local p = (1 - t) ^ 1.5
            circle(W / 2, H / 2, 38 + 16 * t, BG, .6 * p)
            icon(pulse.icon, W / 2, H / 2, 34 + 14 * t, WHITE, p)
        else pulse = nil end
    end
    if not locked then spinner(now); skip(o); bubble(now) end
    if #out == 0 then layer:remove() else
        layer.res_x, layer.res_y, layer.data = bw, bh, table.concat(out, "\n")
        layer:update()
    end
    -- tombol hanya menangkap klik saat kursor di atasnya; di tempat lain klik tetap milik mpv (geser jendela, klik ganda)
    local hot = press ~= nil or menu ~= nil
    for _, z in ipairs(zones) do hot = hot or z.hot end
    if hot ~= input then
        input = hot
        if hot then mp.enable_key_bindings(SECTION, "allow-hide-cursor") else mp.disable_key_bindings(SECTION) end
    end
    if hot then mp.set_mouse_area(0, 0, bw, bh, SECTION) end
    -- subtitle naik selagi bilah bawah tampil supaya tidak tertutup
    local up = show and not locked and has()
    if up ~= raised then raised = up; mp.set_property_number("sub-pos", up and floor(100 - 9000 / H) or 100) end
end

local ticker, idle
local last = 0
ticker = mp.add_periodic_timer(1 / 60, function()
    local now = mp.get_time()
    local step = (now - last) / .16
    last = now
    local want = show and 1 or 0
    if fade ~= want then fade = want > fade and min(1, fade + step) or max(0, fade - step) end
    render()
    if fade == want and not toast and not pulse and not slow and now >= peek then ticker:kill() end
end)
ticker:kill()
wake = function()
    if not ticker:is_enabled() then last = mp.get_time(); ticker:resume() end
end

local function hide()
    idle:kill()
    if drag or press then return end
    if HOST and show then host("kursor", "hilang") end
    ax, ay = mx, my
    show, menu = false, nil
    wake()
end
idle = mp.add_timeout(HIDE, function() if menu or press or V["pause"] and not locked and hovered then idle:kill(); idle:resume() else hide() end end)
idle:kill()

local function poke()
    if locked and V["fullscreen"] then return end
    if HOST and not show then host("kursor", "tampil") end
    show = true
    idle:kill(); idle:resume()
    wake()
end

-- ------------------------------------------------------------------ mouse

local function at() for i = #zones, 1, -1 do if inside(zones[i]) then return zones[i] end end end

mp.set_key_bindings({
    { "mbtn_left", function()
        local z = press
        press = nil
        if z then
            if z.slide then z.slide(true) elseif inside(z) and z.fn then z.fn() end
        end
        poke()
    end, function()
        local z = at()
        if menu and not (z and z.id:sub(1, 4) == "menu") then menu = nil; poke(); return end    -- klik di luar menu hanya menutupnya
        press = z
        if z and z.slide then z.slide(false) end
        poke()
    end },
    { "mbtn_left_dbl", "ignore" },
    { "wheel_up", function() if menu then menu.top = menu.top - 1; poke() else mp.command("add volume 2") end end },
    { "wheel_down", function() if menu then menu.top = menu.top + 1; poke() else mp.command("add volume -2") end end },
}, SECTION, "force")

mp.observe_property("mouse-pos", "native", function(_, p)
    if not p then return end
    local moved = p.x ~= mx or p.y ~= my
    mx, my = p.x, p.y
    if hovered and not p.hover and not press then hovered = false; hide(); return end
    hovered = p.hover
    if not moved then return end
    if press and press.slide then press.slide(false); poke(); return end
    if not show and ax and math.abs(mx - ax) < MOVE and math.abs(my - ay) < MOVE then return end
    poke()
end)

-- ------------------------------------------------------------------ kunci jendela

local function pin(on)
    pinned = on
    mp.set_property_bool("ontop", on and not mp.get_property_bool("fullscreen"))
    mp.set_property_bool("user-data/ninonime/disematkan", on)
    wake()
end
mp.register_script_message("semat", function(v) pin(v == "ya" or v ~= "tidak" and not pinned) end)
mp.register_script_message("tampil", function() pin(pinned) end)     -- gambar pertama tampil: paksaan paling depan saat dibuka dilepas

local BLOCK = { "f", "MBTN_LEFT_DBL" }   -- layar penuh dicoba saat terkunci: gemboknya muncul supaya jelas kenapa tidak terjadi apa-apa
local function lock(on)
    if on == locked then return end
    if on and mp.get_property_bool("fullscreen") then mp.set_property_bool("fullscreen", false) end     -- diminta dari HP
    if on then V["fullscreen"] = false end
    locked, menu, drag = on, nil, nil
    if on then
        for i, key in ipairs(BLOCK) do mp.add_forced_key_binding(key, "tahan" .. i, poke) end
        mp.set_property_bool("window-maximized", false)
    else
        for i in ipairs(BLOCK) do mp.remove_key_binding("tahan" .. i) end
    end
    mp.set_property_bool("border", not on)
    mp.set_property_bool("user-data/ninonime/terkunci", on)
    poke()
end
mp.register_script_message("kunci", function(v) lock(v == "ya" or v ~= "tidak" and not locked) end)
mp.register_script_message("penuh", function(v)      -- dari HP; kunci jendela dibuka dulu
    if v == "ya" then lock(false) end
    mp.set_property_bool("fullscreen", v == "ya")
end)
mp.register_script_message("pesan", function(s, ms) toast = { s = s, till = mp.get_time() + (tonumber(ms) or 3000) / 1000 }; wake() end)

-- ------------------------------------------------------------------ perubahan dari mpv

local ready = false     -- nilai awal saat dibuka dan pilihan bawaan tiap video bukan perbuatan pemakai: tanpa pesan
local function watch(prop, kind, fn)
    mp.observe_property(prop, kind, function(_, v)
        local old = V[prop]
        V[prop] = v
        if fn and ready and v ~= nil and old ~= nil and v ~= old then fn(v, old) end
        if fade > 0 or toast then wake() end
    end)
end
if HOST then for _, key in ipairs({ "panel", "lewati" }) do mp.observe_property("user-data/ninonime/" .. key, "native", function(prop, v) V[prop] = v; wake() end) end end
for prop, kind in pairs({ ["duration"] = "number", ["demuxer-cache-time"] = "number", ["seekable"] = "bool", ["seeking"] = "bool", ["paused-for-cache"] = "bool",
    ["media-title"] = "string", ["user-data/ninonime/episode"] = "native", ["track-list"] = "native", ["sub-visibility"] = "bool", ["display-hidpi-scale"] = "number", ["osd-dimensions"] = "native" }) do watch(prop, kind) end
if HOST then for _, prop in ipairs({ "seeking", "paused-for-cache" }) do mp.observe_property(prop, "bool", function() wake() end) end end
watch("time-pos", "number")
watch("volume", "number", function(v) if not (press and press.id == "volume") then say(floor(v + .5) .. "%", v <= 0 and "mute" or "vol", clamp(v / 100, 0, 1)) end end)
watch("mute", "bool", function(v) say(v and "Suara mati" or "Suara menyala", v and "mute" or "vol") end)
watch("speed", "number", function(v) say(speed(v), "speed") end)
watch("pause", "bool", function(v) pulse = { icon = v and "pause" or "play", at = mp.get_time() }; wake() end)
mp.observe_property("sid", "native", function(_, id)
    local old = V.sid
    V.sid = id
    if not ready or old == nil or old == id then return end
    for i, t in ipairs(tracks("sub")) do if t.id == id then say("Subtitle: " .. name(t, i, "Subtitle"), "cc"); return end end
    if id == false then say("Subtitle mati", "cc") end
end)
if HOST then
    mp.observe_property("user-data/ninonime/penuh", "native", function(_, on) V["fullscreen"], menu = on == true, nil; wake() end)
    mp.observe_property("user-data/ninonime/disematkan", "native", function(_, on) pinned = on == true; wake() end)
    -- tombol papan ketik; bawaan mpv dimatikan karena banyak yang mengubah gambar atau menyimpan berkas
    local function exact(d) return function() if seekable() then mp.commandv("seek", d, "relative+exact"); peek = mp.get_time() + 1.5; wake() end end end
    local keys = {
        SPACE = "cycle pause", k = "cycle pause", p = "cycle pause", PLAYPAUSE = "cycle pause", PLAY = "set pause no", PAUSE = "set pause yes",
        LEFT = exact(-STEP), RIGHT = exact(STEP), j = exact(-10), l = exact(10), UP = "add volume 5", DOWN = "add volume -5", WHEEL_UP = "add volume 2", WHEEL_DOWN = "add volume -2", m = "cycle mute",
        f = function() host("penuh") end, F11 = function() host("penuh") end, ESC = function() if menu then menu = nil; wake() else host("keluar") end end, MBTN_BACK = function() host("kembali") end,
        c = function() mp.command("cycle sub-visibility"); say(mp.get_property_bool("sub-visibility") and "Subtitle menyala" or "Subtitle mati", "cc") end,
        s = function() host("lewati") end, CLOSE_WIN = function() host("kembali") end,
    }
    for key, what in pairs(keys) do bind(key, "tombol-" .. key, type(what) == "string" and function() mp.command(what) end or what, { repeatable = true }) end
    -- satu klik di video = putar/jeda, dua klik = layar penuh; yang pertama ditahan sebentar supaya klik ganda tidak ikut menjeda
    local tap
    bind("MBTN_LEFT", "ketuk", function()
        if tap then tap:kill(); tap = nil; host("penuh"); return end
        tap = mp.add_timeout(.26, function() tap = nil; if has() then mp.command("cycle pause") end end)
    end)
else mp.observe_property("fullscreen", "bool", function(_, on)
    V["fullscreen"] = on
    if on and locked then mp.set_property_bool("fullscreen", false); poke() end
    if pinned then mp.set_property_bool("ontop", not on) end
    menu = nil
    wake()
end) end
mp.observe_property("window-maximized", "bool", function(_, on)
    if on and locked then mp.set_property_bool("window-maximized", false); poke() end   -- pintasan Windows, ditarik ke tepi layar
end)
mp.register_event("seek", function() if ready then peek = mp.get_time() + 1.5; wake() end end)
mp.register_event("start-file", function() ready, menu, drag = false, nil, nil end)
mp.register_event("playback-restart", function() if not ready then mp.add_timeout(.6, function() ready = true end) end end)
