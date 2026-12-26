// Alur murni fungsi `pc-login` (diuji di test.mjs tanpa server).
export interface Deps {
  /** Email akun yang menyetujui kode ini; null bila belum disetujui / sudah dipakai / rahasia salah. Melempar bila database bermasalah. */
  claim(code: string, secret: string): Promise<string | null>;
  /** Tiket sekali pakai untuk akun itu (tidak ada email yang terkirim). */
  ticket(email: string): Promise<string>;
  /** Tukar tiket jadi sesi baru; jawaban GoTrue apa adanya. */
  session(ticket: string): Promise<Record<string, unknown>>;
  /** Catat sesi baru (nn_pc_login_note) supaya tampil dan bisa diputus dari HP. false = tidak tercatat. */
  record(code: string, secret: string, accessToken: string): Promise<boolean>;
  /** Akhiri sesi yang gagal dicatat. */
  revoke(accessToken: string): Promise<void>;
}
export interface Answer { status: number; body: Record<string, unknown> }

const CODE = /^[A-HJ-NP-Z2-9]{8}$/;
const SECRET = /^[0-9a-f]{64}$/;
const no = (status: number, error: string, error_description: string): Answer => ({ status, body: { error, error_description } });

export async function pcLogin(input: unknown, d: Deps): Promise<Answer> {
  const b = (input ?? {}) as Record<string, unknown>;
  const code = String(b.code ?? ""), secret = String(b.secret ?? "");
  if (!CODE.test(code) || !SECRET.test(secret)) return no(400, "bad_request", "Permintaan tidak sah.");
  try {
    const email = await d.claim(code, secret);
    if (!email) return no(400, "not_approved", "Kode ini sudah tidak berlaku. Pindai kode yang baru.");
    const s = await d.session(await d.ticket(email));
    if (typeof s.access_token !== "string" || typeof s.refresh_token !== "string") return no(503, "server", "Gagal membuka akunmu. Pindai sekali lagi.");
    if (!await d.record(code, secret, s.access_token).catch(() => false)) {
      await d.revoke(s.access_token).catch(() => {});
      return no(503, "server", "Gagal membuka akunmu. Pindai sekali lagi.");
    }
    return { status: 200, body: s };
  } catch { return no(503, "server", "Gagal membuka akunmu. Pindai sekali lagi."); }
}
