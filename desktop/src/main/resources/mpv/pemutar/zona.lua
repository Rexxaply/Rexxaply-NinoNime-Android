-- Bidang yang bisa diklik. Didaftarkan ulang tiap gambar; yang didaftarkan belakangan berada di atas.
local G, D, S = require "gaya", require "gambar", require "keadaan"
local M = { all = {} }

function M.start() M.all = {} end
function M.inside(z) local u = D.u; return S.mx >= z.x * u and S.mx < (z.x + z.w) * u and S.my >= z.y * u and S.my < (z.y + z.h) * u end

-- fn = saat diklik; more.slide = saat ditekan lalu digeser. Selama menu terbuka hanya zona menu yang menanggapi kursor.
function M.add(id, x, y, w, h, fn, more)
    local z = more or {}
    z.id, z.x, z.y, z.w, z.h, z.fn = id, x, y, w, h, fn
    M.all[#M.all + 1] = z
    z.hot = M.inside(z) and not (S.menu and id:sub(1, 4) ~= "menu") or S.press ~= nil and S.press.id == id
    return z.hot
end

function M.at() for i = #M.all, 1, -1 do if M.inside(M.all[i]) then return M.all[i] end end end
function M.any() for _, z in ipairs(M.all) do if z.hot then return true end end return false end

-- tombol ikon; nama tombolnya muncul di atasnya saat disorot
function M.button(id, icon, cx, cy, size, o, fn, color, tip)
    local hot = M.add(id, cx - size / 2, cy - size / 2, size, size, fn)
    if hot then D.rect(cx - size / 2, cy - size / 2, size, size, G.WHITE, .15 * o, size * .32) end
    D.icon(icon, cx, cy, size * .56, color or G.WHITE, o)
    if hot and tip and not S.menu then M.tip = { s = tip, x = cx, y = cy - size / 2 - 22 } end
    return hot
end

-- digambar paling akhir supaya tidak tertutup
function M.tips(o)
    local t = M.tip
    M.tip = nil
    if not t then return end
    local w = D.width(t.s, 13) + 22
    local x = D.clamp(t.x - w / 2, 10, D.w - w - 10)
    D.plate(x, t.y - 15, w, 30, 10, o, .94)
    D.text(D.clean(t.s), x + w / 2, t.y, 13, G.WHITE, o, 5, true)
end

return M
