-- Menu yang muncul di atas panel kontrol: server, resolusi, subtitle, audio, kecepatan, dan kisi nomor episode.
local G, D, S, Z = require "gaya", require "gambar", require "keadaan", require "zona"
local M = {}
local min, max, floor, ceil = math.min, math.max, math.floor, math.ceil

local function item(l, label, on, fn, note) l.items[#l.items + 1] = { label = label, on = on, fn = fn, note = note } end

local build = {
    cc = function(l)
        l.title = "Subtitle"
        local seen, any = S.v["sub-visibility"] ~= false, false
        for i, t in ipairs(S.tracks("sub")) do
            any = any or t.selected and seen
            item(l, S.track(t, i, "Subtitle"), t.selected and seen, function() S.host("subtitle", "hidup"); mp.set_property_number("sid", t.id); mp.set_property_bool("sub-visibility", true) end)
        end
        table.insert(l.items, 1, { label = "Mati", on = not any, fn = function() S.host("subtitle", "mati"); mp.set_property_bool("sub-visibility", false) end })
    end,
    audio = function(l)
        l.title = "Audio"
        for i, t in ipairs(S.tracks("audio")) do item(l, S.track(t, i, "Audio"), t.selected, function() mp.set_property_number("aid", t.id) end) end
    end,
    speed = function(l)
        l.title = "Kecepatan"
        for _, v in ipairs(G.SPEEDS) do item(l, v == 1 and "Normal" or S.speed(v), math.abs((S.v["speed"] or 1) - v) < .01, function() mp.set_property_number("speed", v) end) end
    end,
    episode = function(l)
        local items, now = S.episodes()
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
                item(l, season > 0 and tostring(e.no) or e.label, e.code == now, function() if e.code ~= now then S.ask(e) end end)
                if e.code == now then l.at = #l.items end
            end end
        end
        l.pick(l.now or l.seasons[1])
    end,
}
local function fromApp(key, title)
    build[key] = function(l)
        l.title = title
        local items, now = S.choice(key)
        for i, it in ipairs(items) do item(l, it.label, i == now, function() if i ~= now then S.host(key, tostring(i)) end end, it.note) end
    end
end
fromApp("server", "Server"); fromApp("resolusi", "Resolusi")

function M.toggle(kind)
    if S.menu and S.menu.kind == kind then S.menu = nil; return end
    local l = { kind = kind, items = {}, top = 0 }
    build[kind](l)
    S.menu = l
end

local function bar(x, y, h, rows, total, o)
    local size = max(h * rows / total, 26)
    local hot = Z.add("menubilah", x - 10, y, 24, h, nil, {
        slide = function() if S.menu then S.menu.top = floor(D.clamp((S.my / D.u - y - size / 2) / (h - size), 0, 1) * (total - rows) + .5) end end })
    D.rect(x, y, 5, h, G.WHITE, .07 * o, 2.5)
    D.rect(x, y + (h - size) * S.menu.top / (total - rows), 5, size, G.WHITE, (hot and .6 or .32) * o, 2.5)
end

local function list(o, floorY)
    local menu, row, w = S.menu, 42, 262
    local rows = min(#menu.items, max(floor((floorY - 110) / row), 2), 9)
    menu.top = D.clamp(menu.top, 0, #menu.items - rows)
    local h = rows * row + 62
    local x, y = D.clamp(menu.x - w / 2, G.EDGE, D.w - w - G.EDGE), floorY - 14 - h
    Z.add("menu", x, y, w, h, function() end)
    D.plate(x, y, w, h, 20, o, .96)
    D.text(menu.title, x + 20, y + 28, 16, G.TX, o, 4, true)
    for i = 1, rows do
        local it, ry = menu.items[i + menu.top], y + 52 + (i - 1) * row
        local hot = Z.add("menu" .. i, x + 10, ry, w - 20, row - 3, function() it.fn(); S.menu = nil end)
        if it.on then D.rect(x + 10, ry, w - 20, row - 3, G.RED, o, 12) elseif hot then D.rect(x + 10, ry, w - 20, row - 3, G.WHITE, .1 * o, 12) end
        local room = w - 78
        if it.note and it.note ~= "" then
            local n = D.fit(it.note, 12.5, 96)
            room = room - D.width(n, 12.5) + 14
            if not it.on then D.text(D.clean(n), x + w - 24, ry + row / 2 - 1, 12.5, G.MU, o, 6, false) end
        end
        D.text(D.clean(D.fit(it.label, 15, room)), x + 24, ry + row / 2 - 1, 15, it.on and G.WHITE or G.SOFT, o, 4, it.on or hot)
        if it.on then D.icon("check", x + w - 30, ry + row / 2 - 1, 18, G.WHITE, o) end
    end
    if #menu.items > rows then bar(x + w - 8, y + 54, rows * row - 8, rows, #menu.items, o) end
end

-- kotak-kotak nomor episode; daftar panjang digulir roda mouse atau lewat bilah di kanannya
local function grid(o, floorY)
    local menu = S.menu
    local cols, gap, row, w = menu.cols, 7, 44, min(460, D.w - 2 * G.EDGE)
    local total = ceil(#menu.items / cols)
    local tabs = #menu.seasons > 1 and menu.seasons or {}
    local across = #tabs <= 4 and 4 or 7                  -- "Season 2" selama muat, selebihnya "S12"
    local head = ceil(#tabs / across) * 40
    local rows = min(total, max(floor((floorY - 130 - head) / row), 2), 8)
    if menu.at then menu.top, menu.at = ceil(menu.at / cols) - ceil(rows / 2), nil end     -- dibuka di episode yang sedang diputar
    menu.top = D.clamp(menu.top, 0, total - rows)
    local h = rows * row + 66 + head
    local x, y = D.clamp(menu.x - w / 2, G.EDGE, D.w - w - G.EDGE), floorY - 14 - h
    local side = total > rows and 16 or 0
    local cell = (w - 36 - side - gap * (cols - 1)) / cols
    Z.add("menu", x, y, w, h, function() end)
    D.plate(x, y, w, h, 20, o, .96)
    D.text(menu.season > 0 and #tabs == 0 and "Season " .. menu.season or "Episode", x + 20, y + 28, 16, G.TX, o, 4, true)
    D.text(#menu.items .. " episode", x + w - 20, y + 28, 13, G.MU, o, 6, false)
    local tab = (w - 36 - 7 * (across - 1)) / across
    for i, s in ipairs(tabs) do
        local tx, ty = x + 18 + ((i - 1) % across) * (tab + 7), y + 50 + floor((i - 1) / across) * 40
        local on = s == menu.season
        local hot = Z.add("menuseason" .. i, tx, ty, tab, 33, function() menu.pick(s) end)
        D.rect(tx, ty, tab, 33, on and G.GOLD or G.WHITE, (on and 1 or hot and .16 or .07) * o, 11)
        D.text(s == 0 and "Lainnya" or (across == 4 and "Season " or "S") .. s, tx + tab / 2, ty + 16.5, 13.5, on and G.BG or G.TX, o, 5, true)
    end
    y = y + head
    for i = menu.top * cols + 1, min(#menu.items, (menu.top + rows) * cols) do
        local it, n = menu.items[i], i - 1 - menu.top * cols
        local cx, cy = x + 18 + (n % cols) * (cell + gap), y + 52 + floor(n / cols) * row
        local hot = Z.add("menu" .. i, cx, cy, cell, row - gap, function() it.fn(); S.menu = nil end)
        D.rect(cx, cy, cell, row - gap, it.on and G.RED or G.WHITE, (it.on and 1 or hot and .22 or .08) * o, 11)
        D.text(D.clean(it.label), cx + cell / 2, cy + (row - gap) / 2, 14.5, it.on and G.WHITE or G.TX, o, 5, it.on or hot)
    end
    if side > 0 then bar(x + w - 18, y + 52, rows * row - gap, rows, total, o) end
end

function M.draw(o, floorY)
    if not S.menu or not S.menu.x then return end
    if S.menu.grid then grid(o, floorY) else list(o, floorY) end
end

return M
