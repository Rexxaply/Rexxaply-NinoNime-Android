-- Kontrol di dalam jendela aplikasi: judul di atas, satu panel kaca di bawah berisi garis waktu dan semua tombolnya.
local G, D, S, Z = require "gaya", require "gambar", require "keadaan", require "zona"
local waktu, menu = require "waktu", require "menu"
local M = {}

local function header(o)
    local x, right = G.EDGE, D.w - G.EDGE
    Z.button("kembali", "back", x + 23, 48, 46, o, function() S.host("kembali") end)
    local cx = right - 22
    local function tile(id, icon, on, tip)
        if Z.button(id, icon, cx, 48, 44, o, function() S.host(id) end, on and G.GOLD or G.WHITE) then D.label(tip, cx + 22, 86, 14, G.WHITE, o, 6) end
        cx = cx - 50
    end
    if not S.full() then
        local wide = S.app("panel")
        tile("panel", "list", wide, wide and "Sembunyikan daftar" or "Tampilkan daftar")
        tile("semat", "pin", S.pinned, S.pinned and "Lepas sematan" or "Jendela selalu di atas")
    end
    tile("layang", "float", false, "Putar di jendela melayang")
    if S.app("hp") then tile("hp", "phone", S.app("hp") == "tunggu", S.app("hp") == "tunggu" and "Menunggu HP, klik untuk batal" or "Lanjutkan di HP") end
    local room = cx - x - 70
    local head, ep = (S.v["media-title"] or ""):match("^(.*) · ([^·]+)$")
    head = head or S.v["media-title"] or ""
    local from = S.app("sumber")      -- "NinoNime 1, 1080p"
    if D.h > 300 and (ep or from) then
        D.text(D.clean(D.fit(head, 22, room)), x + 60, 37, 22, G.WHITE, o, 4, true)
        local at = x + 60
        if ep then D.text(D.clean(ep), at, 65, 15, G.GOLD, o, 4, true); at = at + D.width(ep, 15) + 14 end
        if from and from ~= "" and D.w > 560 then D.text(D.clean(D.fit(from, 14.5, room - at + x + 60)), at, 65, 14.5, G.SOFT, o, 4, false) end
    else D.text(D.clean(D.fit(head, 21, room)), x + 60, 48, 21, G.WHITE, o, 4, true) end
end

local function volume(x, y, o)
    local vol, mute = S.v["volume"] or 100, S.v["mute"]
    Z.button("suara", (mute or vol <= 0) and "mute" or "vol", x, y, 42, o, function() mp.command("cycle mute") end, nil, mute and "Nyalakan suara" or "Matikan suara")
    if D.w < 860 then return x + 21 end
    local x0, w = x + 28, 92
    local hot = Z.add("volume", x0 - 6, y - 15, w + 12, 30, nil, {
        slide = function() mp.set_property_number("volume", math.floor(100 * D.clamp((S.mx / D.u - x0) / w, 0, 1) + .5)); if S.v["mute"] then mp.set_property_bool("mute", false) end end })
    local f, h = mute and 0 or D.clamp(vol / 100, 0, 1), hot and 7 or 5
    D.rect(x0, y - h / 2, w, h, G.WHITE, .22 * o, h / 2)
    if f > 0 then D.rect(x0, y - h / 2, math.max(w * f, h), h, G.WHITE, o, h / 2) end
    if hot then D.circle(x0 + w * f, y, 7.5, G.WHITE, o) end
    return x0 + w
end

local function dock(o)
    local x, w = G.EDGE, D.w - 2 * G.EDGE
    local top = D.h - G.EDGE + 4 - G.DOCK
    local y = top + 63
    D.plate(x, top, w, G.DOCK, 24, o, .78)
    waktu.draw(x + 24, x + w - 24, top + 23, o, true)

    -- kiri: putar, episode, mundur dan maju, suara, jam
    local l = x + 46
    local hot = Z.add("putar", l - 25, y - 25, 50, 50, function() mp.command("cycle pause") end)
    D.circle(l, y, hot and 25 or 23, G.RED, o)
    D.icon(S.v["pause"] and "play" or "pause", l, y, 26, G.WHITE, o)
    l = l + 52
    local before, after = S.beside(-1), S.beside(1)
    if before and D.w > 760 then Z.button("sebelum", "prev", l, y, 42, o, function() S.ask(before) end, nil, "Episode sebelumnya"); l = l + 44 end
    if after then Z.button("lanjut", "next", l, y, 42, o, function() S.ask(after) end, nil, "Berikutnya: " .. (tonumber(after.label) and "episode " or "") .. after.label); l = l + 44 end
    if S.seekable() and D.w > 660 then
        for _, d in ipairs({ -1, 1 }) do
            Z.button(d < 0 and "mundur" or "maju", "rew", l, y, 42, d < 0 and o or 0, function() mp.commandv("seek", d * G.STEP, "relative+exact") end, nil, d < 0 and "Mundur 5 detik" or "Maju 5 detik")
            if d > 0 then D.icon("rew", l, y, 42 * .56, G.WHITE, o, true) end
            D.text(tostring(G.STEP), l, y + 1.5, 8.5, G.WHITE, o, 5, true)
            l = l + 44
        end
    end
    l = volume(l, y, o)
    if D.w > 560 then
        local now = S.clock(S.drag and S.drag.f * S.v["duration"] or S.v["time-pos"])
        D.text(now, l + 20, y, 15, G.WHITE, o, 4, true)
        D.text("/ " .. S.clock(S.v["duration"]), l + 30 + D.width(now, 15), y, 15, G.MU, o, 4, false)
    end

    -- kanan: layar penuh, lalu semua pilihan
    local r = x + w - 42
    Z.button("penuh", S.full() and "unfull" or "full", r, y, 42, o, function() S.host("penuh") end, nil, S.full() and "Keluar dari layar penuh" or "Layar penuh")
    local function open(kind, icon, tip, on)
        r = r - 46
        Z.button(kind, icon, r, y, 42, o, function() menu.toggle(kind) end, on and G.GOLD or G.WHITE, tip)
        if S.menu and S.menu.kind == kind then S.menu.x = r end
    end
    local function chip(kind, text, tip)
        local cw = D.width(text, 14.5) + 26
        r = r - 25 - cw - 4
        local over = Z.add(kind, r, y - 18, cw, 36, function() menu.toggle(kind) end)
        local on = S.menu and S.menu.kind == kind
        D.rect(r, y - 18, cw, 36, G.WHITE, (over and .24 or .12) * o, 12)
        D.text(D.clean(text), r + cw / 2, y, 14.5, on and G.GOLD or G.WHITE, o, 5, true)
        if over and not S.menu then Z.tip = { s = tip, x = r + cw / 2, y = y - 40 } end
        if on then S.menu.x = r + cw / 2 end
        r = r + 25
    end
    if #S.episodes() > 1 and (S.full() or not S.app("panel")) then open("episode", "list", "Daftar episode") end
    if D.w > 480 then
        local subs = S.tracks("sub")
        if #subs > 0 then
            local on = false
            for _, t in ipairs(subs) do on = on or t.selected and S.v["sub-visibility"] ~= false end
            open("cc", "cc", "Subtitle", on)
        end
        if #S.tracks("audio") > 1 then open("audio", "audio", "Audio") end
        if #S.choice("server") > 1 then open("server", "server", "Server") end
    end
    if D.w > 700 then
        r = r - 2
        chip("speed", S.speed(S.v["speed"]), "Kecepatan")
        local list, now = S.choice("resolusi")
        if list[now] then chip("resolusi", list[now].label, "Resolusi") end
    end
    return top
end

-- tombol putar besar di tengah selama dijeda
local function centre(o)
    if not S.v["pause"] or S.busy() or S.menu then return end
    local cx, cy, r = D.w / 2, D.h / 2 - 10, D.h < 400 and 30 or 44
    local hot = Z.add("tengah", cx - r, cy - r, 2 * r, 2 * r, function() mp.set_property_bool("pause", false) end)
    D.circle(cx, cy, r + 9, G.WHITE, (hot and .24 or .14) * o)
    D.circle(cx, cy, r, G.RED, o)
    D.icon("play", cx + 1.5, cy, r * .98, G.WHITE, o)
end

function M.draw(o)
    if not S.has() then return end      -- layar tunggunya milik aplikasi
    D.shade(true, 170, .74, o); D.shade(false, 230, .6, o)
    header(o); centre(o)
    local top = dock(o)
    menu.draw(o, top); Z.tips(o)
end

-- tinggi tempat yang dipakai panel, untuk menaikkan subtitle dan tombol lewati
function M.room() return G.DOCK + G.EDGE end

return M
