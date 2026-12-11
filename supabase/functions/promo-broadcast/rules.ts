// Aturan murni promo-broadcast (diuji di test.mjs).

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const TOPIC = /^[A-Za-z0-9_.~%-]{1,100}$/;

export function parseRequest(b: unknown): { ok: true; id: string } | { ok: false; error: string } {
  const id = b && typeof b === "object" ? (b as Record<string, unknown>).promo_event_id : undefined;
  if (typeof id !== "string" || !UUID.test(id)) return { ok: false, error: "promo_event_id (uuid) wajib." };
  return { ok: true, id: id.toLowerCase() };
}

/** Daftar topic dari env (dipisah koma), hanya yang valid; bawaan: produksi + dev. */
export function topics(env: string | undefined): string[] {
  const l = (env ?? "ninonime_promo,ninonime_dev_promo").split(",").map((s) => s.trim()).filter((s) => TOPIC.test(s));
  return [...new Set(l)];
}

export interface PromoRow {
  id: string; title: string; message: string; event_type: string; multiplier: number; discount_percent: number;
  banner_url: string | null; starts_at: string; ends_at: string; is_active: boolean; push_sent_at: string | null;
}

/** Layak dikirim? Mengembalikan alasan penolakan (kode HTTP + pesan) atau null. */
export function blocker(p: PromoRow | null, now = new Date()): { status: number; error: string } | null {
  if (!p) return { status: 404, error: "Promo tidak ditemukan." };
  if (p.push_sent_at) return { status: 409, error: "Push untuk promo ini sudah pernah dikirim." };
  if (!p.is_active) return { status: 409, error: "Promo tidak aktif." };
  if (new Date(p.ends_at) <= now) return { status: 409, error: "Promo sudah berakhir." };
  return null;
}

const clip = (s: string, n: number) => (s.length > n ? s.slice(0, n - 1) + "…" : s);

/** Muatan data FCM (semua nilai string). Teks bawaan bila message kosong. */
export function buildData(p: PromoRow): Record<string, string> {
  const def = p.event_type === "topup_bonus" ? `Top-Up ${Number(p.multiplier)}x koin sedang berlangsung!`
    : p.event_type === "shop_discount" ? `Diskon ${p.discount_percent}% di toko kosmetik!` : "Ada kabar baru dari NinoNime.";
  const d: Record<string, string> = {
    kind: "promo", promo_id: p.id, event_type: p.event_type,
    title: clip(p.title, 80), body: clip(p.message?.trim() ? p.message.trim() : def, 200), ends_at: p.ends_at,
  };
  if (p.banner_url) d.banner_url = p.banner_url;
  return d;
}
