-- Keadaan pemutar: nilai properti mpv terakhir, titipan dari aplikasi (user-data/ninonime/*), dan percakapan dengannya.
local M = {
    v = {},                              -- nilai properti mpv terakhir
    mx = -1, my = -1,                    -- kursor (piksel)
    show = false, fade = 0,              -- kontrol diminta tampil; kepekatannya sekarang 0..1
    hovered = false, locked = false, pinned = false,
    drag = nil, menu = nil, press = nil, -- geseran garis waktu; menu yang terbuka; zona yang sedang ditekan
    toast = nil, pulse = nil,            -- pesan kecil di atas; kedipan putar/jeda di tengah
    peek = 0,                            -- hanya garis waktu yang tampil (maju/mundur dari papan ketik) sampai waktu ini
    floating = mp.get_opt("ninonime-layang") == "ya",
    wake = function() end,               -- diisi main.lua: meminta gambar ulang
}
local V = M.v

function M.app(key) return V["user-data/ninonime/" .. key] end
function M.host(...) mp.commandv("script-message", "ninonime-app", ...) end
function M.has() return V["time-pos"] ~= nil and (V["duration"] or 0) > 0 end
function M.seekable() return V["seekable"] ~= false and M.has() end
function M.full() return M.app("penuh") == true end
function M.busy() return M.has() and (V["paused-for-cache"] or V["seeking"]) and not V["pause"] end

function M.tracks(kind)
    local l = {}
    for _, t in ipairs(V["track-list"] or {}) do if t.type == kind then l[#l + 1] = t end end
    return l
end
function M.track(t, i, word) return t.title or t.lang and t.lang:upper() or word .. " " .. i end
function M.speed(v) return (string.format("%.2f", v or 1):gsub("0+$", ""):gsub("%.$", "")) .. "x" end
function M.clock(t)
    t = math.floor(math.max(t or 0, 0))
    local h, m, s = math.floor(t / 3600), math.floor(t % 3600 / 60), t % 60
    return h > 0 and string.format("%d:%02d:%02d", h, m, s) or string.format("%02d:%02d", m, s)
end

-- pilihan dari aplikasi: { now = nomor, items = { { label, note } } }
function M.choice(key) local c = M.app(key); return c and c.items or {}, c and c.now or 0 end
function M.episodes() local e = M.app("episode"); return e and e.items or {}, e and e.now or 0 end
function M.beside(step)
    local items, now = M.episodes()
    for i, e in ipairs(items) do if e.code == now then return items[i + step] end end
end
function M.ask(e) if e then mp.commandv("script-message", "ninonime-episode", string.format("%d", e.code)) end end

function M.say(s, icon, bar) M.toast = { s = s, icon = icon, bar = bar, till = mp.get_time() + 1.5 }; M.wake() end

return M
