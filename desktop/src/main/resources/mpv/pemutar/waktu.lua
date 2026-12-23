-- Garis waktu: bagian yang sudah dimuat, tanda lagu pembuka dan penutup, pegangan yang membesar, dan jam di titik yang disorot.
local G, D, S, Z = require "gaya", require "gambar", require "keadaan", require "zona"
local M = {}
local min, max = math.min, math.max

function M.draw(x0, x1, y, o, full)
    local V = S.v
    local dur, pos = V["duration"], V["time-pos"]
    local w = x1 - x0
    local hot = full and S.seekable() and Z.add("waktu", x0 - 8, y - 15, w + 16, 30, nil, {
        slide = function(done)
            local f = D.clamp((S.mx / D.u - x0) / w, 0, 1)
            S.drag = { f = f }
            if done then mp.commandv("seek", f * dur, "absolute+exact"); V["time-pos"], S.drag = f * dur, nil end
        end })
    local f = S.drag and S.drag.f or D.clamp(pos / dur, 0, 1)
    local h = hot and 9 or 5.5
    D.rect(x0, y - h / 2, w, h, G.WHITE, .22 * o, h / 2)
    local ahead = D.clamp((V["demuxer-cache-time"] or 0) / dur, 0, 1)
    if ahead > f then D.rect(x0, y - h / 2, w * ahead, h, G.WHITE, .26 * o, h / 2) end
    for _, b in ipairs(S.app("babak") or {}) do
        local a, z = D.clamp(b.from / dur, 0, 1), D.clamp(b.to / dur, 0, 1)
        D.rect(x0 + w * a, y - h / 2, max(w * (z - a), 3), h, G.GOLD, .62 * o, h / 2)
    end
    if f > 0 then D.rect(x0, y - h / 2, max(w * f, h), h, G.RED, o, h / 2) end
    if full then
        if hot then D.circle(x0 + w * f, y, 14, G.RED, .28 * o) end
        D.circle(x0 + w * f, y, hot and 8.5 or 6.5, G.WHITE, o)
    end
    if hot and not S.menu then
        local p = D.clamp((S.mx / D.u - x0) / w, 0, 1)
        local s = S.clock(p * dur)
        for _, b in ipairs(S.app("babak") or {}) do if p * dur >= b.from and p * dur <= b.to then s = b.label .. "  " .. s end end
        local bw = D.width(s, 14.5) + 28
        local cx = D.clamp(x0 + w * p, G.EDGE + bw / 2, D.w - G.EDGE - bw / 2)
        D.plate(cx - bw / 2, y - 56, bw, 34, 11, o, .95)
        D.text(D.clean(s), cx, y - 39, 14.5, G.WHITE, o, 5, true)
    end
end

return M
