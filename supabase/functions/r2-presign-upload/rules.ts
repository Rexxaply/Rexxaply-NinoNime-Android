// Aturan murni (tanpa jaringan) untuk unggahan aset kosmetik ke R2 — diuji di test.mjs.

export const MAX_BYTES = 8 * 1024 * 1024;                 // batas satu aset WebP animasi
const FOLDERS = new Set(["regular", "special"]);
// nama: huruf kecil/angka/_/-, diakhiri salah satu sufiks konvensi (_anim | _static | _intro_anim) + .webp
const NAME = /^[a-z0-9][a-z0-9_-]{0,80}?_(intro_anim|anim|static)\.webp$/;

export type UploadResult =
  | { ok: true; key: string; kind: "anim" | "static" | "intro_anim"; size: number }
  | { ok: false; error: string };

export function validateUpload(b: unknown): UploadResult {
  if (!b || typeof b !== "object") return { ok: false, error: "Body harus objek JSON." };
  const { folder, filename, contentType, size } = b as Record<string, unknown>;
  if (typeof folder !== "string" || !FOLDERS.has(folder)) return { ok: false, error: "folder harus 'regular' atau 'special'." };
  if (typeof filename !== "string") return { ok: false, error: "filename wajib." };
  const m = NAME.exec(filename);
  if (!m) return { ok: false, error: "Nama berkas harus huruf kecil/angka/_/- dan berakhiran _anim.webp, _static.webp, atau _intro_anim.webp." };
  if (contentType !== "image/webp") return { ok: false, error: "contentType harus image/webp." };
  if (typeof size !== "number" || !Number.isInteger(size) || size < 1 || size > MAX_BYTES) return { ok: false, error: `size wajib bilangan bulat 1..${MAX_BYTES} byte.` };
  return { ok: true, key: `cosmetics/${folder}/${filename}`, kind: m[1] as "anim" | "static" | "intro_anim", size };
}

export function publicUrlFor(base: string, key: string): string {
  return base.replace(/\/+$/, "") + "/" + key.split("/").map(encodeURIComponent).join("/");
}
