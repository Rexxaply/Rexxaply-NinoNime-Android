-- Tetikus dan papan ketik. Bawaan mpv dimatikan karena banyak yang mengubah gambar atau menyimpan berkas.
local G, D, S, Z = require "gaya", require "gambar", require "keadaan", require "zona"
local layang = require "layang"
local M = {}
local SECTION = "ninonime"
local MOVE = 3        -- geseran lebih kecil diabaikan
local idle, ax, ay, active

local function hide()
    idle:kill()
    if S.drag or S.press then return end
    if S.show then S.host("kursor", "hilang") end
    ax, ay = S.mx, S.my
    S.show, S.menu = false, nil
    S.wake()
end
idle = mp.add_timeout(G.HIDE, function() if S.menu or S.press or S.v["pause"] and not S.locked and S.hovered then idle:kill(); idle:resume() else hide() end end)
idle:kill()

function M.poke()
    if not S.show then S.host("kursor", "tampil") end
    S.show = true
    idle:kill(); idle:resume()
    S.wake()
end

-- tombol hanya menangkap klik saat kursor di atasnya; di tempat lain klik berarti putar/jeda, atau menggeser jendela melayang
function M.arm()
    local hot = S.press ~= nil or S.menu ~= nil or Z.any()
    if hot ~= active then
        active = hot
        if hot then mp.enable_key_bindings(SECTION, "allow-hide-cursor") else mp.disable_key_bindings(SECTION) end
    end
    if hot then mp.set_mouse_area(0, 0, D.pw, D.ph, SECTION) end
end

mp.set_key_bindings({
    { "mbtn_left", function()
        local z = S.press
        S.press = nil
        if z then if z.slide then z.slide(true) elseif Z.inside(z) and z.fn then z.fn() end end
        M.poke()
    end, function()
        local z = Z.at()
        if S.menu and not (z and z.id:sub(1, 4) == "menu") then S.menu = nil; M.poke(); return end    -- klik di luar menu hanya menutupnya
        S.press = z
        if z and z.slide then z.slide(false) end
        M.poke()
    end },
    { "mbtn_left_dbl", "ignore" },
    { "wheel_up", function() if S.menu then S.menu.top = S.menu.top - 1; M.poke() else mp.command("add volume 2") end end },
    { "wheel_down", function() if S.menu then S.menu.top = S.menu.top + 1; M.poke() else mp.command("add volume -2") end end },
}, SECTION, "force")

mp.observe_property("mouse-pos", "native", function(_, p)
    if not p then return end
    local moved = p.x ~= S.mx or p.y ~= S.my
    S.mx, S.my = p.x, p.y
    if S.hovered and not p.hover and not S.press then S.hovered = false; hide(); return end
    S.hovered = p.hover
    if not moved then return end
    if S.press and S.press.slide then S.press.slide(false); M.poke(); return end
    if not S.show and ax and math.abs(S.mx - ax) < MOVE and math.abs(S.my - ay) < MOVE then return end
    M.poke()
end)

local function hop(d) return function() if S.seekable() then mp.commandv("seek", d, "relative+exact"); S.peek = mp.get_time() + 1.5; S.wake() end end end
local function subtitle() mp.command("cycle sub-visibility"); S.say(mp.get_property_bool("sub-visibility") and "Subtitle menyala" or "Subtitle mati", "cc") end
local function ahead() S.ask(S.beside(1)) end
-- tombol cadangan yang sedang tersembunyi tidak dijalankan diam-diam: tekanan pertama memunculkan kontrolnya, yang kedua melewati
local function skip()
    if (S.app("lewati") or {}).ikut and not S.show then if not S.locked then M.poke() end else S.host("lewati") end
end
local keys = {
    SPACE = "cycle pause", k = "cycle pause", p = "cycle pause", PLAYPAUSE = "cycle pause", PLAY = "set pause no", PAUSE = "set pause yes",
    LEFT = hop(-G.STEP), RIGHT = hop(G.STEP), j = hop(-10), l = hop(10), UP = "add volume 5", DOWN = "add volume -5", WHEEL_UP = "add volume 2", WHEEL_DOWN = "add volume -2", m = "cycle mute",
    c = subtitle, s = skip, n = ahead, N = ahead, [">"] = ahead, NEXT = ahead,
}
if S.floating then
    keys.CLOSE_WIN = function() S.host("tutup") end
    keys.w, keys.f, keys.ESC, keys.MBTN_LEFT_DBL = nil, nil, nil, nil
    local back = function() if not S.locked then S.host("layang") end end
    keys.w, keys.f, keys.MBTN_LEFT_DBL = back, back, back
    keys.g = function() layang.lock(not S.locked); M.poke() end
else
    keys.f, keys.F11 = function() S.host("penuh") end, function() S.host("penuh") end
    keys.w = function() S.host("layang") end
    keys.ESC = function() if S.menu then S.menu = nil; S.wake() else S.host("keluar") end end
    keys.MBTN_BACK, keys.CLOSE_WIN = function() S.host("kembali") end, function() S.host("kembali") end
    -- satu klik di video = putar/jeda, dua klik = layar penuh; yang pertama ditahan sebentar supaya klik ganda tidak ikut menjeda
    local tap
    keys.MBTN_LEFT = function()
        if tap then tap:kill(); tap = nil; S.host("penuh"); return end
        tap = mp.add_timeout(.26, function() tap = nil; if S.has() then mp.command("cycle pause") end end)
    end
end
for key, what in pairs(keys) do mp.add_forced_key_binding(key, "tombol-" .. key, type(what) == "string" and function() mp.command(what) end or what, { repeatable = true }) end

return M
