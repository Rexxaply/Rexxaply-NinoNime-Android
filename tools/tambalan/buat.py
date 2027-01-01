"""Membuat tambalan pembaruan APK: buat.py BARU.apk FOLDER_LAMA FOLDER_HASIL

FOLDER_LAMA berisi <versionCode>.apk. Hasilnya tambalan-<versionCode>.bin dan daftar.json (SHA-256 APK lama -> tambalannya).
Formatnya dibaca app/src/main/java/com/ninonime/app/data/BinaryPatch.kt; ubah keduanya bersama-sama.
"""
import hashlib, json, os, pathlib, struct, sys, time, zlib
from concurrent.futures import ProcessPoolExecutor

import bsdiff4.core

WORTH = 0.5  # tambalan yang lebih besar dari separuh APK tidak dipakai
BUDGET = 10 * 60  # detik; lewat dari ini, versi tertua yang belum dimulai dilewati supaya rilisnya tidak tertahan


def pack(old: bytes, new: bytes) -> bytes:
    raw, diff, extra = bsdiff4.core.diff(old, new)
    control = [bsdiff4.core.decode_int64(raw[i:i + 8]) for i in range(0, len(raw), 8)]  # deretan (jumlahkan, salin, geser)
    out = bytearray(struct.pack(">q", len(new)))
    d = e = at = 0
    for i in range(0, len(control), 3):
        add, copy, seek = control[i:i + 3]
        if add or copy:
            out += struct.pack(">qii", at if add else 0, add, copy) + diff[d:d + add] + extra[e:e + copy]
        d += add; e += copy; at += add + seek
    return b"NNT1" + zlib.compress(bytes(out), 9)


def sha(b: bytes) -> str:
    return hashlib.sha256(b).hexdigest()


def one(job):
    old_file, new_file, out_dir, until = job
    if time.time() > until:
        return None
    old = pathlib.Path(old_file).read_bytes()
    patch = pack(old, pathlib.Path(new_file).read_bytes())
    name = f"tambalan-{pathlib.Path(old_file).stem}.bin"
    pathlib.Path(out_dir, name).write_bytes(patch)
    return sha(old), {"file": name, "size": len(patch), "sha256": sha(patch)}


def main(new_file, old_dir, out_dir):
    size = pathlib.Path(new_file).stat().st_size
    olds = sorted(pathlib.Path(old_dir).glob("[0-9]*.apk"), key=lambda p: int(p.stem), reverse=True)  # terbaru dulu: paling banyak dipakai
    until = time.time() + BUDGET
    # satu tambalan butuh sekitar 1,5 GB memori, jadi paling banyak empat sekaligus
    with ProcessPoolExecutor(min(4, os.cpu_count() or 1)) as pool:
        done = list(pool.map(one, [(str(p), new_file, out_dir, until) for p in olds]))
    found = dict(r for r in done if r)
    if len(found) < len(olds):
        print(f"{len(olds) - len(found)} versi tertua dilewati karena waktunya habis")
    kept = {}
    for key, p in found.items():
        if p["size"] <= size * WORTH:
            kept[key] = p
        else:
            pathlib.Path(out_dir, p["file"]).unlink()
        print(f"{p['file']}: {p['size'] / 1e6:.2f} MB dari {size / 1e6:.1f} MB{'' if key in kept else ' (tidak dipakai)'}")
    pathlib.Path(out_dir, "daftar.json").write_text(json.dumps(kept))


if __name__ == "__main__":
    main(*sys.argv[1:])
