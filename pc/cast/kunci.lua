-- Kunci jendela NinoNime PC. Tombol gembok di pojok kanan atas, hanya saat videonya dalam jendela (bukan layar penuh).
-- Terkunci = tinggal gambar video: tanpa bilah judul dan tanpa kontrol, dan tidak bisa masuk layar penuh sampai kuncinya dibuka.
-- Jendelanya tetap bisa digeser dan diubah ukurannya, dan tetap terkunci saat ganti episode.

local HIDE = 2       -- detik diam sebelum tombolnya hilang
local MOVE = 3       -- geseran lebih kecil diabaikan: kursor memang digeser satu titik saat Cast mulai (quietCursor)
local SECTION = "ninonime-kunci"

local locked, shown, over, hovered = false, false, false, false
local mx, my, ax, ay = -1, -1, nil, nil
local bw, bh, size = 0, 0, 0      -- ukuran jendela dan sisi tombol, dalam piksel
local layer = mp.create_osd_overlay("ass-events")
layer.z = 50

local function fullscreen() return mp.get_property_bool("fullscreen", false) end

local function layout()
    bw, bh = mp.get_osd_size()
    local scale = mp.get_property_number("display-hidpi-scale", 1)
    size = math.floor(math.min(44 * scale, bw / 4, bh / 4))
end

local function box()
    local gap = math.floor(size * 0.3)
    return bw - gap - size, gap, bw - gap, gap + size
end

local function shape(color, alpha, path)
    return string.format("{\\an7\\pos(0,0)\\bord0\\shad0\\1c&H%s&\\1a&H%s&\\p1}%s{\\p0}", color, alpha, path)
end

local function rounded(x0, y0, x1, y1, r)
    local k = r * 0.4477
    return string.format("m %.1f %.1f l %.1f %.1f b %.1f %.1f %.1f %.1f %.1f %.1f l %.1f %.1f b %.1f %.1f %.1f %.1f %.1f %.1f l %.1f %.1f b %.1f %.1f %.1f %.1f %.1f %.1f l %.1f %.1f b %.1f %.1f %.1f %.1f %.1f %.1f",
        x0 + r, y0, x1 - r, y0, x1 - k, y0, x1, y0 + k, x1, y0 + r, x1, y1 - r, x1, y1 - k, x1 - k, y1, x1 - r, y1,
        x0 + r, y1, x0 + k, y1, x0, y1 - k, x0, y1 - r, x0, y0 + r, x0, y0 + k, x0 + k, y0, x0 + r, y0)
end

-- gagang gembok: setengah lingkaran berkaki; terbuka = terangkat dan kaki kanannya lepas dari badan
local function shackle(cx, top, r, w, foot, open)
    local out, base = {}, top + r
    local right = open and base + r * 0.35 or foot
    local function add(x, y) out[#out + 1] = string.format("%s %.1f %.1f", #out == 0 and "m" or "l", x, y) end
    add(cx - r, foot)
    for i = 0, 16 do local a = math.pi * (1 - i / 16); add(cx + r * math.cos(a), base - r * math.sin(a)) end
    add(cx + r, right); add(cx + r - w, right)
    for i = 0, 16 do local a = math.pi * i / 16; add(cx + (r - w) * math.cos(a), base - (r - w) * math.sin(a)) end
    add(cx - r + w, foot)
    return table.concat(out, " ")
end

local function draw()
    if not shown then layer:remove(); return end
    local x0, y0, x1, y1 = box()
    local cx, u = (x0 + x1) / 2, size / 44
    local fg = over and "FFFFFF" or "E6E0DC"
    local lift = locked and 0 or 3 * u
    local parts = {
        shape(over and "443227" or "18100B", over and "18" or "50", rounded(x0, y0, x1, y1, size * 0.27)),
        shape(fg, "00", shackle(cx, y0 + 11 * u - lift, 6.5 * u, 2.4 * u, y0 + 22 * u, not locked)),
        shape(fg, "00", rounded(cx - 9.5 * u, y0 + 20 * u, cx + 9.5 * u, y0 + 33.5 * u, 3 * u)),
    }
    if over and bw > size * 7 then
        parts[#parts + 1] = string.format("{\\an6\\pos(%.1f,%.1f)\\fs%.1f\\b1\\bord%.1f\\shad0\\1c&HFFFFFF&\\3c&H18100B&}%s",
            x0 - 10 * u, (y0 + y1) / 2, 17 * u, 1.6 * u, locked and "Buka kunci" or "Kunci jendela")
    end
    layer.res_x, layer.res_y, layer.data = bw, bh, table.concat(parts, "\n")
    layer:update()
end

local timer
local function hide()
    timer:kill()
    ax, ay = mx, my
    if not shown then return end
    shown, over = false, false
    mp.disable_key_bindings(SECTION)
    draw()
end
timer = mp.add_timeout(HIDE, function() hide() end)
timer:kill()

local function show()
    if fullscreen() then return end
    layout()
    if size < 12 then return end
    if not shown then
        shown = true
        mp.enable_key_bindings(SECTION, "allow-vo-dragging+allow-hide-cursor")
    end
    local x0, y0, x1, y1 = box()
    mp.set_mouse_area(x0, y0, x1, y1, SECTION)
    over = mx >= x0 and mx < x1 and my >= y0 and my < y1
    timer:kill(); timer:resume()
    draw()
end

-- Percobaan masuk layar penuh saat terkunci: gemboknya muncul supaya jelas kenapa tidak terjadi apa-apa.
local BLOCK = { "f", "MBTN_LEFT_DBL" }
local function set(on)
    if on and fullscreen() or on == locked then return end
    locked = on
    if on then
        for i, key in ipairs(BLOCK) do mp.add_forced_key_binding(key, "tahan" .. i, show) end
        mp.set_property_bool("window-maximized", false)
    else
        for i in ipairs(BLOCK) do mp.remove_key_binding("tahan" .. i) end
    end
    mp.set_property_bool("border", not on)
    mp.commandv("script-message-to", "osc", "osc-visibility", on and "never" or "auto", "no-osd")
    mp.set_property_bool("user-data/ninonime/terkunci", on)
    show()
end

local down = false
mp.set_key_bindings({
    { "mbtn_left", function() if down and over then set(not locked) end; down = false end, function() down = true end },
    { "mbtn_left_dbl", "ignore" },
}, SECTION, "force")

mp.observe_property("mouse-pos", "native", function(_, p)
    if not p then return end
    local moved = p.x ~= mx or p.y ~= my
    mx, my = p.x, p.y
    if hovered and not p.hover then hovered = false; hide(); return end
    hovered = p.hover
    if not moved then return end
    if not shown and ax and math.abs(mx - ax) < MOVE and math.abs(my - ay) < MOVE then return end
    show()
end)
mp.observe_property("osd-dimensions", "native", function() if shown then show() end end)
-- jalan lain ke layar penuh (pintasan Windows, ditarik ke tepi layar) ikut dibatalkan
mp.observe_property("fullscreen", "bool", function(_, on)
    if on and locked then mp.set_property_bool("fullscreen", false); show() elseif on then hide() end
end)
mp.observe_property("window-maximized", "bool", function(_, on)
    if on and locked then mp.set_property_bool("window-maximized", false); show() end
end)
mp.register_script_message("kunci", function(v) set(v == "ya" or v ~= "tidak" and not locked) end)
