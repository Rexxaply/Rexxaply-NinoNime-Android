-- Jendela melayang: mpv memegang jendelanya sendiri, bisa digeser dan diubah ukurannya, dengan kunci dan sematan seperti di penerima Cast.
-- Terkunci = tinggal gambar video dan gemboknya; ukurannya tidak bisa berubah tidak sengaja.
local G, D, S, Z = require "gaya", require "gambar", require "keadaan", require "zona"
local waktu = require "waktu"
local M = {}

function M.pin(on)
    S.pinned = on
    mp.set_property_bool("ontop", on)
    S.host("sematlayang", on and "ya" or "tidak")
    S.wake()
end

function M.lock(on)
    S.locked, S.drag = on, nil
    mp.set_property_bool("user-data/ninonime/terkunci", on)
    S.host("terkunci", on and "ya" or "tidak")
    S.wake()
end

local function corner(o)
    local cx = D.w - 28
    local function tile(id, icon, on, fn)
        local hot = Z.add(id, cx - 19, 9, 38, 38, fn)
        D.rect(cx - 19, 9, 38, 38, hot and G.LINE or G.BG, (hot and .95 or .7) * o, 12)
        D.icon(icon, cx, 28, 21, on and G.GOLD or G.WHITE, o)
        cx = cx - 44
    end
    if S.locked then tile("kunci", "lock", true, function() M.lock(false) end); return end
    tile("tutup", "x", false, function() S.host("tutup") end)
    tile("kunci", "unlock", false, function() M.lock(true) end)
    tile("semat", "pin", S.pinned, function() M.pin(not S.pinned) end)
    cx = 28
    tile("layang", "dock", false, function() S.host("layang") end)
end

function M.draw(o)
    if S.locked then corner(o); return end
    if not S.has() then return end
    D.shade(true, 110, .7, o); D.shade(false, 130, .8, o)
    corner(o)
    local cx, cy = D.w / 2, D.h / 2
    if not S.busy() then
        local hot = Z.add("putar", cx - 28, cy - 28, 56, 56, function() mp.command("cycle pause") end)
        D.circle(cx, cy, hot and 29 or 27, G.RED, o)
        D.icon(S.v["pause"] and "play" or "pause", cx, cy, 30, G.WHITE, o)
    end
    if D.w > 330 then
        local before, after = S.beside(-1), S.beside(1)
        if before then Z.button("sebelum", "prev", cx - 66, cy, 46, o, function() S.ask(before) end) end
        if after then Z.button("lanjut", "next", cx + 66, cy, 46, o, function() S.ask(after) end) end
    end
    local head, ep = (S.v["media-title"] or ""):match("^(.*) · ([^·]+)$")
    local y = D.h - 44
    local clock = S.clock(S.v["time-pos"]) .. " / " .. S.clock(S.v["duration"])
    local cw = D.width(clock, 12.5)
    local room = D.w - 44 - cw
    if ep then
        local ew = math.min(D.width(ep, 13), room * .5)
        D.text(D.clean(D.fit(ep, 13, room * .5)), 18, y, 13, G.GOLD, o, 4, true)
        D.text(D.clean(D.fit(head, 13, room - ew - 20)), 18 + ew + 12, y, 13, G.WHITE, o, 4, true)
    else D.text(D.clean(D.fit(head or S.v["media-title"] or "", 13, room)), 18, y, 13, G.WHITE, o, 4, true) end
    D.text(clock, D.w - 18, y, 12.5, G.SOFT, o, 6, false)
    waktu.draw(18, D.w - 18, D.h - 20, o, true)
end

-- belum ada gambar: aplikasinya yang tahu sedang apa ("Menyiapkan NinoNime 1…", "Semua server gagal")
function M.wait(spin)
    D.rect(0, 0, D.w, D.h, G.BG, 1)
    local t = S.app("tunggu") or {}
    local cy = D.h / 2
    if t.busy ~= false then spin(D.w / 2, cy - 44, 20) end
    D.text(D.clean(D.fit(t.title or "NinoNime", 17, D.w - 60)), D.w / 2, cy + 6, 17, G.WHITE, 1, 5, true)
    D.text(D.clean(D.fit(t.note or "", 13, D.w - 60)), D.w / 2, cy + 32, 13, G.SOFT, 1, 5, false)
    corner(1)
end

function M.room() return 66 end

return M
