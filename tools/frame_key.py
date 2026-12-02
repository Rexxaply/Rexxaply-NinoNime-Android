#!/usr/bin/env python3
"""Ubah gambar bingkai/label berlatar polos jadi PNG transparan siap pakai.

Bingkai : python3 tools/frame_key.py frame <rank 1-8> <gambar>   -> frame_rank_N.png (lubang di tengah transparan, ukuran dinormalkan)
Label   : python3 tools/frame_key.py plate <rank 1-8> <gambar>   -> plate_rank_N.png (dipangkas, latar transparan)
Sesudahnya: python3 tools/frame_key.py gen   -> menulis FrameArt.kt (rasio lubang tiap bingkai, label yang tersedia).
Warna latar diambil dari piksel pojok kiri atas; warna lubang dari piksel tengah.
"""
import sys, json, os
import numpy as np
import cv2
from PIL import Image
from scipy import ndimage as ndi

RES = os.path.join(os.path.dirname(__file__), '..', 'app/src/main/res/drawable-nodpi')
KT = os.path.join(os.path.dirname(__file__), '..', 'app/src/main/java/com/ninonime/app/ui/screens/FrameArt.kt')
META = os.path.join(os.path.dirname(__file__), 'frame_meta.json')

def key_alpha(a, bg, tol=60, soft=55):
    d = np.sqrt(((a[:, :, :3].astype(float) - np.array(bg, float)) ** 2).sum(axis=2))
    al = np.clip((d - tol) / soft, 0, 1)
    return al

def despill(a, bg, al):
    out = a[:, :, :3].astype(float).copy()
    bgv = np.array(bg, float)
    m = (al < 1) & (al > 0)
    # lepas campuran warna latar di tepi: c = (p - (1-al)*bg)/al
    safe = np.maximum(al[m], 1e-3)[:, None]
    out[m] = np.clip((out[m] - (1 - safe) * bgv) / safe, 0, 255)
    return out

def frame(rank, path, gold=False, tint=None):
    im = Image.open(path).convert('RGB'); a = np.asarray(im)
    h, w = a.shape[:2]
    bg = a[2, 2]; hole_col = a[h // 2, w // 2]
    al = key_alpha(a, bg)
    if bg[1] > 200 and bg[0] < 80 and bg[2] < 80:  # latar hijau: buang juga halo hijau di sekitar cahaya
        gs = a[:, :, 1].astype(float) - np.maximum(a[:, :, 0], a[:, :, 2])
        lo = 50 if gold else 95
        al = np.minimum(al, 1 - np.clip((gs - lo) / (210 - lo), 0, 1))
    mag = bg[0] > 200 and bg[2] > 200 and bg[1] < 80  # latar magenta
    if mag:
        ms = np.minimum(a[:, :, 0], a[:, :, 2]).astype(float) - a[:, :, 1]
        lo, hi = (30, 190) if gold else (95, 210)
        al = np.minimum(al, 1 - np.clip((ms - lo) / (hi - lo), 0, 1))
    # lubang: area warna latar yang terhubung ke tengah gambar (bukan latar luar)
    near = np.sqrt(((a.astype(float) - hole_col.astype(float)) ** 2).sum(axis=2)) < 70
    lab, _ = ndi.label(near)
    l = lab[h // 2, w // 2]
    hole = lab == l if l else np.zeros_like(near)
    hole = ndi.binary_fill_holes(hole)
    ys, xs = np.nonzero(hole)
    if len(ys) < 100: sys.exit('lubang tengah tidak terdeteksi: pastikan tengahnya polos satu warna')
    cy, cx = ys.mean(), xs.mean(); hr = (hole.sum() / np.pi) ** .5
    al[hole] = 0
    rgb = despill(a, bg, al)
    if bg[1] > 200 and bg[0] < 80 and bg[2] < 80:  # hilangkan sisa warna hijau di tepi
        m = (al < .98) | ((rgb[:, :, 1] > 150) & (rgb[:, :, 1] - np.maximum(rgb[:, :, 0], rgb[:, :, 2]) > 25))
        mx = np.maximum(rgb[:, :, 0], rgb[:, :, 2])
        rgb[:, :, 1] = np.where(m, np.minimum(rgb[:, :, 1], mx * .8 + 4), rgb[:, :, 1])
    if mag:  # sisa warna magenta di tepi/cahaya -> merah
        ms2 = np.minimum(rgb[:, :, 0], rgb[:, :, 2]) - rgb[:, :, 1]
        m = (al < .98) | (ms2 > 40)
        rgb[:, :, 2] = np.where(m, np.minimum(rgb[:, :, 2], rgb[:, :, 1] * .8 + 4), rgb[:, :, 2])
    if gold and mag:  # cahaya suci di atas magenta jadi merah muda: ganti jadi emas hangat
        msr = np.minimum(rgb[:, :, 0], rgb[:, :, 2]) - rgb[:, :, 1]
        m = ((al < .93) | (msr > 22))[:, :, None]
        tint = np.array([255, 228, 150], float)
        rgb = np.where(m, rgb * .15 + tint * .85, rgb)
    elif gold:  # cahaya emas di atas hijau jadi kuning-kehijauan: tarik hijaunya ke emas
        edge = cv2.dilate((al < .98).astype(np.uint8), np.ones((31, 31), np.uint8)) > 0
        m = edge & (rgb[:, :, 1] > rgb[:, :, 0] * .8) & (rgb[:, :, 2] < rgb[:, :, 1] * .9)
        rgb[:, :, 1] = np.where(m, np.minimum(rgb[:, :, 1], rgb[:, :, 0] * .78 + 4), rgb[:, :, 1])
    if tint is not None:  # warna cahaya: piksel setengah transparan / berbau hijau diganti warna rank
        gsr = rgb[:, :, 1] - np.maximum(rgb[:, :, 0], rgb[:, :, 2])
        m = ((al < .96) | (gsr > 3))[:, :, None]
        rgb = np.where(m, rgb * .06 + np.array(tint, float) * .94, rgb)
    rgba = np.dstack([rgb, al * 255]).astype(np.uint8)
    # kotak isi terjauh dari pusat lubang (simetris) -> kanvas persegi
    yy, xx = np.nonzero(al > .05)
    half = int(max(cx - xx.min(), xx.max() - cx, cy - yy.min(), yy.max() - cy)) + 4
    canvas = Image.new('RGBA', (half * 2, half * 2), (0, 0, 0, 0))
    canvas.paste(Image.fromarray(rgba, 'RGBA'), (int(round(half - cx)), int(round(half - cy))))
    out = canvas.resize((1024, 1024), Image.LANCZOS)
    os.makedirs(RES, exist_ok=True)
    out.save(os.path.join(RES, f'frame_rank_{rank}.png'), optimize=True)
    meta = json.load(open(META)) if os.path.exists(META) else {'frames': {}, 'plates': {}}
    meta['frames'][str(rank)] = round(hr / half, 4)
    json.dump(meta, open(META, 'w'), indent=1); print('bingkai', rank, 'rasio lubang', meta['frames'][str(rank)])

def plate(rank, path):
    im = Image.open(path).convert('RGB'); a = np.asarray(im)
    bg = a[2, 2]; al = key_alpha(a, bg, 50, 45)
    rgb = despill(a, bg, al); rgba = np.dstack([rgb, al * 255]).astype(np.uint8)
    ys, xs = np.nonzero(al > .05)
    im2 = Image.fromarray(rgba, 'RGBA').crop((xs.min(), ys.min(), xs.max() + 1, ys.max() + 1))
    s = 640 / im2.width
    im2 = im2.resize((640, max(1, round(im2.height * s))), Image.LANCZOS)
    os.makedirs(RES, exist_ok=True)
    im2.save(os.path.join(RES, f'plate_rank_{rank}.png'), optimize=True)
    meta = json.load(open(META)) if os.path.exists(META) else {'frames': {}, 'plates': {}}
    meta['plates'][str(rank)] = round(im2.height / im2.width, 4)
    json.dump(meta, open(META, 'w'), indent=1); print('label', rank, 'tinggi/lebar', meta['plates'][str(rank)])

def gen():
    meta = json.load(open(META)) if os.path.exists(META) else {'frames': {}, 'plates': {}}
    f = ', '.join(f'{k} to {v}f' for k, v in sorted(meta['frames'].items()))
    p = ', '.join(f'{k} to {v}f' for k, v in sorted(meta['plates'].items()))
    open(KT, 'w').write(f'''package com.ninonime.app.ui.screens

/** DIHASILKAN oleh tools/frame_key.py. Rasio jari-jari lubang tiap bingkai lukisan (nomor rank 1-8) dan rasio tinggi/lebar label. */
internal object FrameArt {{
    val hole: Map<Int, Float> = mapOf({f})
    val plate: Map<Int, Float> = mapOf({p})
}}
''')
    print('FrameArt.kt ditulis')

if __name__ == '__main__':
    c = sys.argv[1]
    if c == 'frame': frame(int(sys.argv[2]), sys.argv[3], 'gold' in sys.argv[4:], next((tuple(int(x) for x in a[5:].split(',')) for a in sys.argv[4:] if a.startswith('tint=')), None))
    elif c == 'plate': plate(int(sys.argv[2]), sys.argv[3])
    elif c == 'gen': gen()
    else: sys.exit(__doc__)
