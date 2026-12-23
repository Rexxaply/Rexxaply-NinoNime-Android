-- Menggambar dengan bentuk ASS. Semua ukuran dalam satuan desain (kanvas 1280 x 720) lalu dikalikan skala jendela.
local G = require "gaya"
local ikon = require "ikon"
local M = { w = 0, h = 0, u = 1, pw = 0, ph = 0 }      -- w, h = kanvas; pw, ph = piksel; u = skala
local layer = mp.create_osd_overlay("ass-events")
layer.z = 50
local out = {}
local floor, min, max = math.floor, math.min, math.max

function M.clamp(v, a, b) return max(a, min(b, v)) end
local function bgr(c) return c:sub(5, 6) .. c:sub(3, 4) .. c:sub(1, 2) end
local function alpha(o) return string.format("%02X", floor(255 * (1 - M.clamp(o, 0, 1)) + .5)) end

-- true bila ukuran kanvasnya berubah
function M.resize(floating)
    local pw, ph = mp.get_osd_size()
    if not pw or pw <= 0 or ph <= 0 then return nil end
    local dpi = mp.get_property_number("display-hidpi-scale", 1)
    local u = floating and M.clamp(pw / 560, .7 * dpi, 1.6 * dpi) or M.clamp(min(pw / 1280, ph / 720), .74 * dpi, 2.4 * max(dpi, 1))
    u = min(u, pw / 300, ph / 168)      -- jendela sangat kecil: ikut mengecil
    local changed = M.w ~= pw / u or M.h ~= ph / u
    M.pw, M.ph, M.u, M.w, M.h = pw, ph, u, pw / u, ph / u
    return changed
end

function M.start() out = {} end
function M.empty() return #out == 0 end
function M.flush()
    if #out == 0 then layer:remove(); return end
    layer.res_x, layer.res_y, layer.data = M.pw, M.ph, table.concat(out, "\n")
    layer:update()
end

function M.shape(path, color, o, x, y, k, extra)
    if o <= .004 then return end
    local s = (k or 1) * M.u * 100
    out[#out + 1] = string.format("{\\an7\\pos(%.1f,%.1f)\\bord0\\shad0\\fscx%.2f\\fscy%.2f\\1c&H%s&\\1a&H%s&%s\\p1}%s{\\p0}", (x or 0) * M.u, (y or 0) * M.u, s, s, bgr(color), alpha(o), extra or "", path)
end

function M.rect(x, y, w, h, color, o, r, extra)
    if w <= 0 or h <= 0 then return end
    r = min(r or 0, w / 2, h / 2)
    if r <= 0 then return M.shape(string.format("m 0 0 l %.2f 0 l %.2f %.2f l 0 %.2f", w, w, h, h), color, o, x, y, 1, extra) end
    local c = r * .4477
    M.shape(string.format("m %.2f 0 l %.2f 0 b %.2f 0 %.2f %.2f %.2f %.2f l %.2f %.2f b %.2f %.2f %.2f %.2f %.2f %.2f l %.2f %.2f b %.2f %.2f 0 %.2f 0 %.2f l 0 %.2f b 0 %.2f %.2f 0 %.2f 0",
        r, w - r, w - c, w, c, w, r, w, h - r, w, h - c, w - c, h, w - r, h, r, h, c, h, h - c, h - r, r, c, c, r), color, o, x, y, 1, extra)
end

function M.circle(cx, cy, r, color, o) M.rect(cx - r, cy - r, 2 * r, 2 * r, color, o, r) end

-- bidang bergaris tepi tipis, dipakai panel kontrol dan menu
function M.plate(x, y, w, h, r, o, solid)
    M.rect(x - 1, y - 1, w + 2, h + 2, G.WHITE, .13 * o, r + 1)
    M.rect(x, y, w, h, G.BG, (solid or .8) * o, r)
end

-- flip: dicerminkan lewat putaran sumbu tegak di titik tengahnya
function M.icon(name, cx, cy, size, color, o, flip)
    M.shape(ikon[name], color, o, cx - size / 2, cy - size / 2, size / 24, flip and string.format("\\org(%.1f,%.1f)\\fry180", cx * M.u, cy * M.u) or "")
end

function M.clean(s) return (tostring(s):gsub("[\r\n]", " "):gsub("\\", "\\\226\129\160"):gsub("{", "\\{")) end

-- 1.56: libass menghitung tinggi baris, bukan tinggi huruf, jadi angka ini mengembalikannya ke ukuran yang diminta
-- an = letak titik acuan (4 kiri-tengah, 5 tengah, 6 kanan-tengah)
function M.text(s, x, y, size, color, o, an, bold, extra)
    if o <= .004 then return end
    out[#out + 1] = string.format("{\\an%d\\pos(%.1f,%.1f)\\fnPlus Jakarta Sans\\fs%.1f\\b%d\\bord0\\shad0\\q2\\1c&H%s&\\1a&H%s&%s}%s", an, x * M.u, y * M.u, size * M.u * 1.56, bold and 1 or 0, bgr(color), alpha(o), extra or "", s)
end

-- tulisan dengan tepi gelap, untuk yang berdiri langsung di atas video
function M.label(s, x, y, size, color, o, an)
    M.text(s, x, y, size, color, o, an, true, "\\bord" .. string.format("%.1f", 1.5 * M.u) .. "\\3c&H" .. bgr(G.BG) .. "&\\3a&H" .. alpha(.75 * o) .. "&")
end

-- lebar kira-kira; huruf Asia selebar tingginya
function M.width(s, size)
    local n = 0
    for c in s:gmatch("[%z\1-\127\194-\244][\128-\191]*") do n = n + (#c >= 3 and 1 or c:match("[%sil.,:;'|!%(%)·/]") and .3 or c:match("[%umw]") and .74 or .57) end
    return n * size
end

function M.fit(s, size, room)
    if M.width(s, size) <= room then return s end
    local keep, w = {}, size * .6
    for c in s:gmatch("[%z\1-\127\194-\244][\128-\191]*") do
        w = w + M.width(c, size)
        if w > room then break end
        keep[#keep + 1] = c
    end
    return (table.concat(keep):gsub("%s+$", "")) .. "…"
end

-- gelap yang memudar ke arah video, supaya tulisan terbaca di gambar terang
function M.shade(top, height, strength, o)
    local n, px = 24, floor(height * M.u)
    for i = 0, n - 1 do
        -- tepi tiap lapis tepat di piksel utuh; kalau tidak, sambungannya terlihat sebagai garis
        local a, b = floor(px * i / n), floor(px * (i + 1) / n)
        M.rect(0, (top and a or M.ph - b) / M.u, M.w, (b - a) / M.u, G.BLACK, strength * (1 - (i + .5) / n) ^ 1.6 * o)
    end
end

return M
