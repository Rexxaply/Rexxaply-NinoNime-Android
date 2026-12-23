"""Membuat pc/cast/tampilan/ikon.lua: ikon dan logo NinoNime sebagai bentuk ASS. Jalankan ulang bila ikonnya berubah.
   pip install shapely svgpathtools; python3 pc/alat/ikon.py"""
import pathlib, re
from shapely import affinity
from shapely.geometry import LineString, Point, Polygon, box
from shapely.geometry.polygon import orient
from shapely.ops import unary_union
from svgpathtools import parse_path

ROOT = pathlib.Path(__file__).resolve().parents[2]
UI = ROOT / "app/src/main/java/com/ninonime/app/ui"
STROKE = 2.0
ICONS = {  # sama dengan PIcons / NnIcons di aplikasi HP, kanvas 24
    "play": ["M8 5.2v13.6l10.8-6.800z"], "pause": ["M8.500 5v14", "M15.500 5v14"],
    "full": ["M4 9V4h5", "M20 9V4h-5", "M4 15v5h5", "M20 15v5h-5"], "unfull": ["M9 4v5H4", "M15 4v5h5", "M9 20v-5H4", "M15 20v-5h5"],
    "rew": ["M4 12a8 8 0 1 0 2.3-5.6", "M4 4v4h4"],
    "speed": ["M12 13l4-4", "M4.2 17a8 8 0 1 1 15.6 0"],
    "cc": ["M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", "M10.5 10.2a2.2 2.2 0 1 0 0 3.6", "M17.5 10.2a2.2 2.2 0 1 0 0 3.6"],
    "audio": ["M4 15v-3a8 8 0 0 1 16 0v3", "M4 14h3v6H4z", "M17 14h3v6h-3z"],
    "vol": ["M11 5L6 9H2v6h4l5 4z", "M15.5 8.5a5 5 0 0 1 0 7", "M18.5 5.5a9 9 0 0 1 0 13"], "mute": ["M11 5L6 9H2v6h4l5 4z", "M16 9l6 6", "M22 9l-6 6"],
    "lock": ["M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1z", "M8 11V7a4 4 0 0 1 8 0v4"],
    "unlock": ["M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1z", "M8 11V7a4 4 0 0 1 7.6-1.700"],
    "pin": ["M9 4h6l-1 6 3.5 3v2h-11v-2L10 10z", "M12 15v6"],
    "list": ["M9 6h11", "M9 12h11", "M9 18h11", "M4 6h.01", "M4 12h.01", "M4 18h.01"],
    "next": ["M6 5l9 7-9 7z", "M18 5v14"],
    "back": ["M15 5l-7 7 7 7"],
    "x": ["M6 6l12 12", "M18 6 6 18"], "check": ["M5 12l4 4 10-10"],
}
FILLED = {"play"}

def lines(d, step):
    for sub in parse_path(d).continuous_subpaths():
        pts = []
        for seg in sub:
            n = 1 if type(seg).__name__ == "Line" else max(2, int(seg.length() / step))
            pts += [seg.point(i / n) for i in range(n)]
        pts.append(sub[-1].end)
        yield [(p.real, p.imag) for p in pts], abs(sub[0].start - sub[-1].end) < 1e-6

def text(shape, digits=2):
    f = lambda v: f"{v:.{digits}f}".rstrip("0").rstrip(".")
    out = []
    for g in getattr(shape, "geoms", [shape]):
        g = orient(g)
        for ring in [g.exterior, *g.interiors]:
            c = list(ring.coords)[:-1]
            out.append("m " + " l ".join(f"{f(x)} {f(y)}" for x, y in c))
    return " ".join(out)

def icon(name):
    parts = []
    for d in ICONS[name]:
        for pts, closed in lines(d, .5):
            parts.append(LineString(pts).buffer(STROKE / 2, quad_segs=5))
            if closed and name in FILLED:
                parts.append(Polygon(pts))
    return unary_union(parts).simplify(.03)

def logo():
    src = (UI / "common/LogoShape.kt").read_text()
    path = lambda n: "".join(re.findall(r'"([^"]*)"', re.search(rf'val {n} = (.*?)(?=\n    (?:const )?val |\n    /\*|\n}})', src, re.S).group(1)))
    area = lambda n: unary_union([Polygon(p).buffer(0) for p, _ in lines(path(n), 12)])
    holes = [float(v) for v in re.search(r"HOLES = floatArrayOf\(([^)]*)\)", src).group(1).replace("f", "").split(",") if v.strip()]
    cut = [area("COUNTER")]
    for x, y in zip(holes[::2], holes[1::2]):
        cut.append(affinity.translate(affinity.rotate(box(-13, -13, 13, 13).buffer(12), 12.7, origin=(0, 0)), x, y))
    cut = unary_union(cut)
    # urutan tumpukan sama dengan Intro.kt; strip sedikit lebih terang karena latarnya gelap
    order = [("RIBBON", "C72327"), ("SHADE", "911820"), ("STRIP", "5A627A"), ("TAIL", "5A627A"), ("TRI", "ECAC3C")]
    fit = lambda g: affinity.scale(affinity.translate(g, -104, -96), 100 / 1446, 100 / 1446, origin=(0, 0))
    return [(c, text(fit(area(n).difference(cut)).simplify(.08))) for n, c in order]

out = ["-- Dibuat oleh pc/alat/ikon.py, jangan diubah dengan tangan. Ikon berkanvas 24, logo selebar 100.", "return {", "ikon = {"]
out += [f'["{n}"] = "{text(icon(n))}",' for n in ICONS]
out += ["},", "logo = {"] + [f'{{ "{c}", "{t}" }},' for c, t in logo()] + ["} }", ""]
(ROOT / "pc/cast/tampilan/ikon.lua").write_text("\n".join(out))
