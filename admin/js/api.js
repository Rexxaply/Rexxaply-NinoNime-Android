// Akses Supabase (supabase-js UMD lokal di vendor/) + Edge Function + unggah ke R2.
import { friendlyError } from "./rules.js";

const cfg = window.NN_ADMIN;
export const sb = window.supabase.createClient(cfg.SUPABASE_URL, cfg.SUPABASE_KEY, {
  auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: false },
});

export async function signIn(email, password) {
  const { data, error } = await sb.auth.signInWithPassword({ email: String(email).trim(), password });
  if (error) throw new Error(friendlyError(error));
  return data;
}
export const signOut = () => sb.auth.signOut();
export async function currentSession() { const { data } = await sb.auth.getSession(); return data.session; }

/** { staff, developer } dari fungsi database (sumber kebenaran tetap RLS/RPC di server; ini hanya untuk menampilkan menu). */
export async function loadRoles() {
  const [s, d] = await Promise.all([sb.rpc("nn_is_staff"), sb.rpc("is_developer")]);
  if (s.error) throw new Error(friendlyError(s.error));
  return { staff: s.data === true, developer: d.data === true };
}

/** Panggil Edge Function dengan JWT sesi. Header sengaja minimal (authorization, apikey, content-type) agar lolos CORS fungsi. */
export async function callFn(name, body) {
  const session = await currentSession();
  if (!session) throw new Error("Sesi habis. Masuk lagi.");
  let res;
  try {
    res = await fetch(`${cfg.SUPABASE_URL}/functions/v1/${name}`, {
      method: "POST",
      headers: { authorization: `Bearer ${session.access_token}`, apikey: cfg.SUPABASE_KEY, "content-type": "application/json" },
      body: JSON.stringify(body),
    });
  } catch { throw new Error("Tidak bisa menghubungi server."); }
  const j = await res.json().catch(() => ({}));
  if (!res.ok || j.ok === false) { const e = new Error(j.error || j.message || `Galat ${res.status}`); e.status = res.status; e.data = j; throw e; }
  return j;
}

/** Unggah WebP ke R2: minta URL bertanda tangan lalu PUT langsung (tidak lewat Supabase). Mengembalikan URL publik. */
export async function uploadR2({ folder, filename, file }) {
  const p = await callFn("r2-presign-upload", { folder, filename, contentType: "image/webp", size: file.size });
  let res;
  try {
    res = await fetch(p.uploadUrl, { method: "PUT", headers: { "content-type": "image/webp" }, body: file });
  } catch {
    throw new Error("Unggahan ke R2 gagal terkirim. Biasanya aturan CORS bucket belum dipasang untuk alamat panel ini (lihat r2-cors.json).");
  }
  if (!res.ok) throw new Error(`R2 menolak unggahan (HTTP ${res.status}). Cek kunci/bucket R2 di secret Supabase.`);
  // ?v=<waktu>: aplikasi menyimpan gambar berdasarkan URL (tanpa cek cache header), jadi berkas yang ditimpa butuh URL baru agar tidak tertahan versi lama. R2 mengabaikan query ini.
  return { url: p.publicUrl + (p.publicUrl.includes("?") ? "&" : "?") + "v=" + Date.now().toString(36), key: p.key };
}
