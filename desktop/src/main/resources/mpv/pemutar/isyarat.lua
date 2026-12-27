-- Yang tampil di atas video: lingkaran tunggu, pesan kecil, kedipan putar/jeda, dan tombol lewati intro atau ending.
local G, D, S, Z = require "gaya", require "gambar", require "keadaan", require "zona"
local M = {}
local slow

function M.spin(cx, cy, r)
    local now = mp.get_time()
    local from, part = now * .9 % 1, .26 + .14 * math.sin(now * 2.6)
    local pts, n, w = {}, 40, r * .19
    for i = 0, n do local t = 2 * math.pi * (from + part * i / n); pts[#pts + 1] = string.format("%.2f %.2f", cx + r * math.sin(t), cy - r * math.cos(t)) end
    for i = n, 0, -1 do local t = 2 * math.pi * (from + part * i / n); pts[#pts + 1] = string.format("%.2f %.2f", cx + (r - w) * math.sin(t), cy - (r - w) * math.cos(t)) end
    D.shape("m " .. pts[1] .. " l " .. table.concat(pts, " ", 2), G.RED, 1)
end

-- true selama masih perlu digambar terus
function M.spinner()
    if not S.busy() then slow = nil; return false end
    slow = slow or mp.get_time()
    if mp.get_time() - slow >= .5 then
        D.circle(D.w / 2, D.h / 2, D.h < 400 and 34 or 48, G.BG, .6)
        M.spin(D.w / 2, D.h / 2, D.h < 400 and 21 or 32)
    end
    return true
end

-- yang letaknya pasti selalu tampil selama lagunya, juga saat kontrol tersembunyi; tombol cadangan (ikut) muncul dan memudar bersama kontrolnya. Naik ke atas panel bawah ([room]) mengikuti kepekatan kontrolnya (o)
function M.skip(o, room)
    local b = S.app("lewati") or {}
    local label, k = b.label, b.ikut and o or 1
    if not label or label == "" or k <= 0 or not S.has() or S.menu then return end
    local small = S.floating
    local size = small and 13 or 16
    local h = small and 34 or 46
    local w = D.width(label:gsub("%d", "0"), size) + (small and 44 or 56)      -- angka dihitung sama lebar supaya tombolnya tidak bergoyang
    local rest, up = small and 44 or 50, room + (small and 20 or 30)            -- jarak dari bawah: di atas garis waktu tipis, atau di atas panel
    local x, y = D.w - (small and 16 or G.EDGE) - w, D.h - h - (rest + (up - rest) * o)
    local hot = Z.add("lewati", x, y, w, h, function() S.host("lewati") end)
    D.plate(x, y, w, h, h / 2, k, .55)
    if hot then D.rect(x, y, w, h, G.WHITE, .16 * k, h / 2) end
    D.text(D.clean(label), x + (small and 16 or 20), y + h / 2, size, G.WHITE, k, 4, true)
    D.icon("next", x + w - (small and 20 or 26), y + h / 2, small and 17 or 21, G.WHITE, k)
end

function M.pulse(o)
    local p = S.pulse
    if not p then return end
    local t = (mp.get_time() - p.at) / .5
    if t >= 1 or p.icon == "pause" and o > .5 then S.pulse = nil; return end
    local a = (1 - t) ^ 1.5
    local r = S.floating and 26 or 42
    D.circle(D.w / 2, D.h / 2 - (S.floating and 0 or 10), r + 18 * t, G.BG, .65 * a)
    D.icon(p.icon, D.w / 2, D.h / 2 - (S.floating and 0 or 10), r * .9 + 14 * t, G.WHITE, a)
end

function M.toast()
    local t = S.toast
    if not t then return end
    local left = t.till - mp.get_time()
    if left <= 0 then S.toast = nil; return end
    local o = math.min(1, left / .2)
    local size = S.floating and 13.5 or 16
    local s = D.fit(t.s, size, D.w - 120)
    local bar = t.bar and (S.floating and 70 or 120) or 0
    local w = D.width(s, size) + 40 + (t.icon and 32 or 0) + (bar > 0 and bar + 14 or 0)
    local h = S.floating and 38 or 48
    local x, y = (D.w - w) / 2, S.floating and 54 or 104
    D.plate(x, y, w, h, h * .32, o, .9)
    x = x + 20
    if t.icon then D.icon(t.icon, x + 10, y + h / 2, 22, G.WHITE, o); x = x + 32 end
    if bar > 0 then
        D.rect(x, y + h / 2 - 3, bar, 6, G.WHITE, .22 * o, 3)
        D.rect(x, y + h / 2 - 3, bar * t.bar, 6, G.RED, o, 3)
        x = x + bar + 14
    end
    D.text(D.clean(s), x, y + h / 2, size, G.WHITE, o, 4, true)
end

return M
