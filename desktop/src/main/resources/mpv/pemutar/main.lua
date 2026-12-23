-- Tampilan pemutar aplikasi NinoNime PC (penerima Cast punya tampilannya sendiri di pc/cast/tampilan). mpv hanya memutar dan menggambar;
-- layar penuh, panel, server, dan riwayat milik aplikasinya: diminta lewat pesan "ninonime-app", keadaannya dibaca dari user-data/ninonime/*.
--   gaya · gambar · keadaan   warna, bentuk, dan nilai yang dipakai bersama
--   zona · masukan            bidang yang bisa diklik, tetikus, papan ketik
--   kontrol · layang          susunan di dalam aplikasi, dan di jendela melayang (--script-opts=ninonime-layang=ya)
--   waktu · menu · isyarat    garis waktu, menu pilihan, dan pesan di atas video
local D, S, Z = require "gambar", require "keadaan", require "zona"
local kontrol, layang, isyarat, masukan = require "kontrol", require "layang", require "isyarat", require "masukan"
local view = S.floating and layang or kontrol
local V = S.v

local raised, drawn = false, 0
local function render()
    drawn = mp.get_time()
    D.start(); Z.start()
    local changed = D.resize(S.floating)
    if changed == nil then return end
    if changed then mp.set_property_number("user-data/ninonime/skala", D.u) end      -- dipakai uji untuk mengeklik tombol
    local o, more = S.fade, false
    if S.floating and not S.has() then layang.wait(isyarat.spin); more = (S.app("tunggu") or {}).busy ~= false
    else
        if o > 0 then view.draw(o)
        elseif not S.locked and S.has() and drawn < S.peek then
            local p = math.min(1, (S.peek - drawn) / .2)
            D.shade(false, 110, .7, p)
            require("waktu").draw(24, D.w - 24, D.h - 30, p, false)
        end
        if not S.locked then
            isyarat.pulse(o)
            more = isyarat.spinner() or more
            isyarat.skip(o, view.room())
            isyarat.toast()
        end
    end
    D.flush()
    masukan.arm()
    -- subtitle naik selagi panel bawah tampil supaya tidak tertutup
    local up = S.show and not S.locked and S.has()
    local rest = S.app("subpos") or 100
    local pos = up and math.min(rest, math.floor(100 - 100 * (view.room() + 4) / D.h)) or rest
    if pos ~= raised then raised = pos; mp.set_property_number("sub-pos", pos) end
    return more
end

local last = 0
local ticker
ticker = mp.add_periodic_timer(1 / 60, function()
    local now = mp.get_time()
    local step = (now - last) / .16
    last = now
    local want = S.show and 1 or 0
    if S.fade ~= want then S.fade = want > S.fade and math.min(1, S.fade + step) or math.max(0, S.fade - step) end
    local more = render()
    if S.fade == want and not S.toast and not S.pulse and not more and now >= S.peek then ticker:kill() end
end)
ticker:kill()
S.wake = function() if not ticker:is_enabled() then last = mp.get_time(); ticker:resume() end end

-- ------------------------------------------------------------------ perubahan dari mpv dan aplikasi

local ready = false     -- nilai awal dan pilihan bawaan tiap video bukan perbuatan pemakai: tanpa pesan
local function watch(prop, kind, fn)
    mp.observe_property(prop, kind, function(_, v)
        local old = V[prop]
        V[prop] = v
        if fn and ready and v ~= nil and old ~= nil and v ~= old then fn(v, old) end
        if S.fade > 0 or S.toast then S.wake() end
    end)
end
for prop, kind in pairs({ ["duration"] = "number", ["seekable"] = "bool", ["media-title"] = "string", ["track-list"] = "native", ["sub-visibility"] = "bool" }) do watch(prop, kind) end
-- datang puluhan kali per detik: garis waktunya cukup digambar ulang empat kali
for _, prop in ipairs({ "time-pos", "demuxer-cache-time" }) do
    mp.observe_property(prop, "number", function(_, v)
        local first = V[prop] == nil or v == nil
        V[prop] = v
        if first or S.fade > 0 and mp.get_time() - drawn > .24 then S.wake() end
    end)
end
for _, prop in ipairs({ "seeking", "paused-for-cache" }) do mp.observe_property(prop, "bool", function(_, v) V[prop] = v; S.wake() end) end
for _, prop in ipairs({ "display-hidpi-scale", "osd-dimensions" }) do mp.observe_property(prop, "native", function() S.wake() end) end
for _, key in ipairs({ "episode", "panel", "penuh", "lewati", "server", "resolusi", "sumber", "babak", "tunggu", "hp", "subpos" }) do
    local prop = "user-data/ninonime/" .. key
    mp.observe_property(prop, "native", function(_, v)
        V[prop] = v
        if key == "penuh" or S.menu and (key == S.menu.kind) then S.menu = nil end
        S.wake()
    end)
end
mp.observe_property("user-data/ninonime/disematkan", "native", function(_, on) if on ~= nil then S.pinned = on == true; S.wake() end end)

watch("volume", "number", function(v) if not (S.press and S.press.id == "volume") then S.say(math.floor(v + .5) .. "%", v <= 0 and "mute" or "vol", D.clamp(v / 100, 0, 1)) end end)
watch("mute", "bool", function(v) S.say(v and "Suara mati" or "Suara menyala", v and "mute" or "vol") end)
watch("speed", "number", function(v) S.say("Kecepatan " .. S.speed(v)) end)
watch("pause", "bool", function(v) S.pulse = { icon = v and "pause" or "play", at = mp.get_time() }; S.wake() end)
mp.observe_property("sid", "native", function(_, id)
    local old = V.sid
    V.sid = id
    if not ready or old == nil or old == id then return end
    for i, t in ipairs(S.tracks("sub")) do if t.id == id then S.say("Subtitle: " .. S.track(t, i, "Subtitle"), "cc"); return end end
end)

mp.register_script_message("pesan", function(t) S.say(t); S.toast.till = mp.get_time() + 4 end)
mp.register_event("seek", function() if ready then S.peek = mp.get_time() + 1.5; S.wake() end end)
mp.register_event("start-file", function() ready, S.menu, S.drag = false, nil, nil; S.wake() end)
mp.register_event("playback-restart", function() if not ready then mp.add_timeout(.6, function() ready = true end) end; S.wake() end)
if S.floating then
    S.pinned = mp.get_property_bool("ontop")
    mp.register_script_message("kunci", function(v) layang.lock(v == "ya") end)
    mp.register_script_message("semat", function(v) layang.pin(v == "ya") end)
end
S.wake()
