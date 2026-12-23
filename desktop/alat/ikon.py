"""Membuat ikon pemutar aplikasi PC sebagai bentuk ASS: desktop/src/main/resources/mpv/pemutar/ikon.lua. Jalankan ulang bila ikonnya berubah.
   pip install shapely svgpathtools; python3 desktop/alat/ikon.py"""
import pathlib
from shapely.geometry import LineString, Polygon
from shapely.geometry.polygon import orient
from shapely.ops import unary_union
from svgpathtools import parse_path

OUT = pathlib.Path(__file__).resolve().parents[1] / "src/main/resources/mpv/pemutar/ikon.lua"
# kanvas 24. Garis: (jalur, tebal); isi: (jalur, "isi") dengan sudut dibulatkan 1 titik
F = "isi"
ICONS = {
    "play": [("M8 5.4v13.2l10.6-6.600z", F)],
    "pause": [("M8.200 5.600v12.800", 3.6), ("M15.800 5.600v12.800", 3.6)],
    "next": [("M5.600 6v12l9-6z", F), ("M18 5.800v12.400", 2.6)],
    "prev": [("M18.400 6v12l-9-6z", F), ("M6 5.800v12.400", 2.6)],
    "rew": [("M5.200 9.200a7.800 7.800 0 1 1-.9 4.300", 2.1), ("M4.600 4.600v5h5", 2.1)],
    "vol": [("M11.300 5.600 7 9.200H3.800v5.600H7l4.300 3.600z", F), ("M15 9.200a4 4 0 0 1 0 5.600", 2.1), ("M17.600 6.400a8 8 0 0 1 0 11.200", 2.1)],
    "mute": [("M11.300 5.600 7 9.200H3.800v5.600H7l4.300 3.600z", F), ("M15.800 9.600l4.800 4.800", 2.1), ("M20.600 9.600l-4.800 4.800", 2.1)],
    "cc": [("M4.600 5.600h14.800a1.400 1.400 0 0 1 1.400 1.400v10a1.400 1.400 0 0 1-1.400 1.400H4.600A1.400 1.400 0 0 1 3.200 17V7a1.400 1.400 0 0 1 1.400-1.400z", 2), ("M6.800 14.600h5.400", 2), ("M15.400 14.600h1.800", 2), ("M6.800 11.200h1.800", 2), ("M11.800 11.200h5.400", 2)],
    "audio": [("M4 15.500V12a8 8 0 0 1 16 0v3.500", 2.1), ("M4.600 14h2.600v5H4.600z", F), ("M16.800 14h2.600v5h-2.600z", F)],
    "server": [("M5 4.600h14a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1z", 2), ("M5 13.400h14a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1z", 2), ("M7.600 7.600h.01", 2.4), ("M7.600 16.400h.01", 2.4), ("M11.600 7.600h4.600", 2), ("M11.600 16.400h4.600", 2)],
    "list": [("M4.200 6.200h9.600", 2.2), ("M4.200 12h9.600", 2.2), ("M4.200 17.800h5.600", 2.2), ("M15.400 13.600v6.400l5-3.200z", F)],
    "full": [("M4.400 9V4.400H9", 2.2), ("M19.600 9V4.400H15", 2.2), ("M4.400 15v4.600H9", 2.2), ("M19.600 15v4.600H15", 2.2)],
    "unfull": [("M9 4.400V9H4.400", 2.2), ("M15 4.400V9h4.600", 2.2), ("M9 19.600V15H4.400", 2.2), ("M15 19.600V15h4.600", 2.2)],
    "float": [("M20.400 10.600V6.400a1.400 1.400 0 0 0-1.400-1.400H5a1.400 1.400 0 0 0-1.400 1.400v10.200A1.400 1.400 0 0 0 5 18h4.600", 2.1), ("M13.600 14h7v5.200h-7z", F)],
    "dock": [("M20.400 9V6.400A1.400 1.400 0 0 0 19 5H5a1.400 1.400 0 0 0-1.400 1.400v11.200A1.400 1.400 0 0 0 5 19h14a1.400 1.400 0 0 0 1.400-1.400V15", 2.1), ("M20 12H10.400", 2.1), ("M13.600 8.600 10.200 12l3.400 3.400", 2.1)],
    "phone": [("M8.200 3.600h7.600a1.600 1.600 0 0 1 1.600 1.600v13.600a1.600 1.600 0 0 1-1.600 1.600H8.200a1.600 1.600 0 0 1-1.600-1.600V5.200a1.600 1.600 0 0 1 1.600-1.600z", 2.1), ("M11 17.200h2", 2)],
    "pin": [("M8.800 4.400h6.400l-.9 6 3.300 2.800v1.200H6.400v-1.200l3.300-2.800z", F), ("M12 14.600v5.600", 2.1)],
    "lock": [("M6.200 11h11.600v8.400H6.200z", F), ("M8.400 10.600V7.800a3.600 3.600 0 0 1 7.200 0v2.800", 2.1)],
    "unlock": [("M6.200 11h11.600v8.400H6.200z", F), ("M8.400 10.600V7.800a3.600 3.600 0 0 1 6.900-1.400", 2.1)],
    "back": [("M14.800 5.400 8.200 12l6.600 6.600", 2.4)],
    "x": [("M6.400 6.400l11.200 11.200", 2.3), ("M17.600 6.400 6.400 17.600", 2.3)],
    "check": [("M5 12.400l4.400 4.400L19.200 7", 2.5)],
}


def points(d, step=.35):
    for sub in parse_path(d).continuous_subpaths():
        pts = []
        for seg in sub:
            n = 1 if type(seg).__name__ == "Line" else max(2, int(seg.length() / step))
            pts += [seg.point(i / n) for i in range(n)]
        pts.append(sub[-1].end)
        yield [(p.real, p.imag) for p in pts]


def shape(parts):
    out = []
    for d, kind in parts:
        for pts in points(d):
            out.append(Polygon(pts).buffer(1, quad_segs=6) if kind == F else LineString(pts).buffer(kind / 2, quad_segs=6))
    return unary_union(out).simplify(.02)


def ass(g):
    f = lambda v: f"{v:.2f}".rstrip("0").rstrip(".")
    out = []
    for part in getattr(g, "geoms", [g]):
        part = orient(part)
        for ring in [part.exterior, *part.interiors]:
            c = list(ring.coords)[:-1]
            out.append("m " + " l ".join(f"{f(x)} {f(y)}" for x, y in c))
    return " ".join(out)


if __name__ == "__main__":
    body = "\n".join(f'["{n}"] = "{ass(shape(p))}",' for n, p in ICONS.items())
    OUT.write_text("-- Dibuat oleh desktop/alat/ikon.py, jangan diubah dengan tangan. Ikon berkanvas 24.\nreturn {\n" + body + "\n}\n")
