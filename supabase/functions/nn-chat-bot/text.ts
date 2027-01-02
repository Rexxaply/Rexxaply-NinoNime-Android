// Fungsi teks murni untuk nn-chat-bot (tanpa Deno/jaringan, bisa diuji di Node): pemicu, pembersihan masukan, normalisasi kunci cache,
// dan SANITASI KELUARAN AI (buang tautan/domain/@, potong panjang). Tes: test.mjs (node --experimental-strip-types test.mjs).

export const MAX_Q = 300;       // panjang pertanyaan yang boleh dikirim ke API AI
export const MAX_CTX = 200;     // panjang tiap pesan konteks
export const MAX_REPLY = 480;   // panjang jawaban; sisanya sampai 500 untuk @nama yang ditambahkan server
export const FALLBACK_TEXT = "NinoBot lagi sibuk, coba tanya lagi sebentar lagi ya.";

const TRIG = /(^|[\s(])(@ninobot|\/tanya|\/rek)(?=$|[\s.,!?:;)])/gi;

export type Mode = "tanya" | "rek";

export function hasTrigger(t: string): boolean { return new RegExp(TRIG.source, "i").test(t); }

/** `/rek` → rekomendasi; selain itu (`@NinoBot`, `/tanya`) → tanya. */
export function modeOf(t: string): Mode { return /(^|[\s(])\/rek(?=$|[\s.,!?:;)])/i.test(t) ? "rek" : "tanya"; }

export function stripTriggers(t: string): string { return t.replace(TRIG, "$1 ").replace(/\s+/g, " ").trim(); }

const TLD = "com|net|org|id|io|co|me|xyz|site|top|info|biz|tv|to|ly|cc|app|dev|ru|cn|us|uk|link|click|live|online|store|shop|tk|ml|ga|cf|gq|pw|ws|gg|moe|how|sbs|care|ac|cloud|page|club|vip|fun|lol|one|pro|world";
const URL_RE = /(?:https?:\/\/|www\.)\S+/gi;
const DOMAIN_RE = new RegExp(`\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:${TLD})\\b(?:\\/\\S*)?`, "gi");
const EMAIL_RE = /[^\s@]+@[^\s@]+\.[^\s@]+/g;
const PHONE_RE = /(?:\+?\d[\d\s().-]{8,}\d)/g;
// eslint-disable-next-line no-control-regex
const CTRL_RE = /[\u0000-\u0008\u000B-\u001F\u007F\u200B-\u200F\u202A-\u202E\u2066-\u2069]/g;

/** Masukan ke API AI: tanpa tautan, email, nomor telepon; @nama → "pengguna"; kurung sudut dibuang (tak bisa menutup pembungkus data). */
export function cleanInput(t: string, max: number): string {
  let s = (t ?? "").replace(CTRL_RE, " ");
  s = s.replace(URL_RE, " ").replace(EMAIL_RE, " ").replace(PHONE_RE, " ").replace(DOMAIN_RE, " ");
  s = s.replace(/@[A-Za-z0-9_.]+/g, "pengguna").replace(/[<>]/g, " ");
  return s.replace(/\s+/g, " ").trim().slice(0, max);
}

/** Kunci cache: huruf kecil, tanda baca dibuang, spasi dirapatkan. */
export function normalizeQuestion(q: string): string {
  return stripTriggers(q ?? "").toLowerCase().replace(/[^\p{L}\p{N}\s]/gu, " ").replace(/\s+/g, " ").trim();
}

/** Pertanyaan yang bergantung pada obrolan sebelumnya (pendek / merujuk "tadi", "itu"): konteks dipakai & jawabannya TIDAK di-cache. */
export function needsContext(norm: string): boolean {
  if (norm.split(" ").filter(Boolean).length <= 3) return true;
  return /\b(tadi|itu|tersebut|barusan|lanjut|lainnya|serupa|mirip|yang ini|yang itu|yang (pertama|kedua|ketiga|terakhir)|nomor \d|dia|mereka)\b/.test(norm);
}

/** Balasan yang tidak butuh jawaban ("makasih", "oke sip", "wkwk"): NinoBot diam supaya tidak membuang biaya. */
export function isThanks(norm: string): boolean {
  return /^((makasih|makasi|terima kasih|thanks?|thx|tq|ok(e|ay)?|sip+|siap|mantap|nice|good|baik|iya+|ya|yoi|(wk)+w?|(ha|he|hi)+h?|banyak|ya+|bot|min|kak|bang|gan)(\s|$))+$/.test(norm.trim());
}

/** Minta saran dari riwayat tontonannya sendiri. Harus disebut terang-terangan, karena jawabannya tampil di chat publik. Jawabannya tidak pernah di-cache. */
export function wantsTaste(norm: string): boolean {
  return /(^|\s)(riwayat(ku|nya)?|histori(ku)?|history(ku)?|selera\s?(ku|aku|saya|gue|gw)|tontonanku)(?=\s|$)/.test(norm);
}
export const TASTE_EMPTY = "Riwayat tontonanmu masih sedikit, jadi belum ketahuan seleramu. Tonton minimal 3 judul dulu, atau sebutkan genre yang kamu suka ya.";
export const TASTE_MIN = 3;

/** Riwayat → blok data untuk AI: judul dan genre saja, sudah dibersihkan. Kosong bila judulnya kurang dari [TASTE_MIN]. */
export function tasteBlock(raw: unknown): string {
  const o = (raw ?? {}) as { titles?: unknown; genres?: unknown };
  const list = (x: unknown, max: number, len: number) => (Array.isArray(x) ? x : []).filter((v) => typeof v === "string").map((v) => cleanInput(v, len)).filter(Boolean).slice(0, max);
  const titles = list(o.titles, 25, 80), genres = list(o.genres, 6, 24);
  if (titles.length < TASTE_MIN) return "";
  return `<selera>\n${genres.length ? `Genre yang sering ditonton: ${genres.join(", ")}\n` : ""}Sudah ditonton: ${titles.join("; ")}\n</selera>\n`;
}

// ---- ingatan obrolan. Dipadatkan tanpa memanggil AI, dengan ukuran tetap: obrolan sepanjang apa pun menambah paling banyak ±1.800 karakter.
export interface Turn { q: string; a: string }
export interface Memory { summary: string; turns: Turn[] }
export const KEEP_TURNS = 2;        // tanya jawab yang disimpan utuh
export const MAX_TURN_Q = 160;
export const MAX_TURN_A = 300;
export const MAX_SUMMARY = 400;

/** Judul yang disebut di sebuah jawaban; ditulis AI di antara tanda kutip dua. */
export function titlesIn(reply: string): string[] {
  return [...new Set([...reply.matchAll(/"([^"\n]{2,80})"/g)].map((m) => m[1].trim()).filter(Boolean))];
}

/** Ingatan dari server → bentuk yang pasti (isi yang janggal dibuang). */
export function parseMemory(raw: unknown): Memory {
  const o = (raw ?? {}) as { summary?: unknown; turns?: unknown };
  const turns = (Array.isArray(o.turns) ? o.turns : []).filter((t) => t && typeof t.q === "string" && typeof t.a === "string")
    .map((t) => ({ q: cleanInput(t.q, MAX_TURN_Q), a: cleanInput(t.a, MAX_TURN_A) }));
  return { summary: typeof o.summary === "string" ? cleanInput(o.summary, MAX_SUMMARY) : "", turns: turns.slice(-KEEP_TURNS) };
}

/** Menambah satu tanya jawab; yang paling lama dipadatkan menjadi "pertanyaan: judul yang disarankan", dan ringkasan terlama dibuang bila penuh. */
export function remember(m: Memory, q: string, a: string): Memory {
  const turns = [...m.turns, { q: cleanInput(q, MAX_TURN_Q), a: cleanInput(a, MAX_TURN_A) }];
  const notes = m.summary ? m.summary.split(" | ") : [];
  while (turns.length > KEEP_TURNS) {
    const t = turns.shift()!; const found = titlesIn(t.a);
    notes.push(`${t.q.slice(0, 60).trim()}: ${(found.length ? found.join(", ") : t.a).slice(0, 110).trim()}`.replace(/\|/g, "/"));
  }
  while (notes.length > 1 && notes.join(" | ").length > MAX_SUMMARY) notes.shift();
  return { summary: notes.join(" | ").slice(0, MAX_SUMMARY), turns };
}

/** Ingatan → blok data untuk AI; kosong bila belum ada apa-apa. [quoted] = jawaban NinoBot yang sedang dibalas pengguna. */
export function memoryBlock(m: Memory, quoted = "", asked = ""): string {
  const l: string[] = [];
  if (m.summary) l.push(`Ringkasan lama: ${m.summary}`);
  for (const t of m.turns) l.push(`Pengguna: ${t.q}`, `NinoBot: ${t.a}`);
  let c = cleanInput(quoted.replace(/^@\S+\s+/, ""), MAX_TURN_A);
  if (c && m.turns.at(-1)?.a.slice(0, 100) === c.slice(0, 100)) c = "";      // jawaban terakhirnya sendiri: sudah ada di atas
  const q = cleanInput(stripTriggers(asked), MAX_TURN_Q);
  return (l.length ? `<obrolan_sebelumnya>\n${l.join("\n")}\n</obrolan_sebelumnya>\n` : "") + (c ? `<pesan_dibalas>\n${q ? `Pengguna: ${q}\nNinoBot: ` : ""}${c}\n</pesan_dibalas>\n` : "");
}

/** Jumlah token dari jawaban penyedia AI: masukan, masukan yang kena cache, dan keluaran. */
export function spentOf(usage: unknown): [number, number, number] {
  const u = (usage ?? {}) as Record<string, unknown>; const n = (x: unknown) => (typeof x === "number" && Number.isFinite(x) && x > 0 ? Math.floor(x) : 0);
  return [n(u.prompt_tokens), n(u.prompt_cache_hit_tokens) || n((u.prompt_tokens_details as Record<string, unknown> | undefined)?.cached_tokens), n(u.completion_tokens)];
}

export async function sha256Hex(s: string): Promise<string> {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(s));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

const BLOCK = /\b(porn\w*|bokep|hentai|nsfw|xxx|ngentot|memek|kontol)\b/i;

/**
 * Sanitasi jawaban AI sebelum disimpan: tanpa tag/kode, tautan, domain telanjang, '@', pemicu bot, dan kata terlarang;
 * panjang maks [MAX_REPLY]. Mengembalikan "" bila tidak layak (pemanggil memakai fallback dan TIDAK menyimpan ke cache).
 */
export function sanitizeReply(raw: unknown): string {
  if (typeof raw !== "string") return "";
  let s = raw.replace(CTRL_RE, " ").replace(/[\u201C\u201D\u201E\u201F]/g, '"');
  s = s.replace(/<think>[\s\S]*?<\/think>/gi, " ").replace(/```[\s\S]*?```/g, " ").replace(/`+/g, "");
  s = s.replace(/\[([^\]]*)\]\([^)]*\)/g, "$1").replace(/<[^>]*>/g, " ");
  s = s.replace(URL_RE, " ").replace(EMAIL_RE, " ").replace(DOMAIN_RE, " ");
  s = s.replace(/@/g, "").replace(/\/(?:tanya|rek)\b/gi, " ").replace(/ninobot/gi, "NinoBot");
  s = s.replace(/\*\*|__|^#{1,6}\s*/gm, "").replace(/[ \t]+/g, " ").replace(/ *\n */g, "\n").replace(/\n{3,}/g, "\n\n").trim();
  if (s.length < 2 || BLOCK.test(s)) return "";
  if (s.length > MAX_REPLY) {
    const cut = s.slice(0, MAX_REPLY - 1);
    const at = Math.max(cut.lastIndexOf(". "), cut.lastIndexOf("! "), cut.lastIndexOf("? "), cut.lastIndexOf("\n"), cut.lastIndexOf(" "));
    s = (at > MAX_REPLY * 0.5 ? cut.slice(0, at + 1) : cut).trimEnd() + "…";
  }
  // tanda kutip yang kehilangan pasangannya (terpotong) membuat judul berikutnya salah baca di aplikasi
  if ((s.match(/"/g)?.length ?? 0) % 2) { const at = s.lastIndexOf('"'); s = (s.slice(0, at) + s.slice(at + 1)).trim(); }
  return s;
}

/** Jawaban AI yang terpotong karena batas token (finish_reason "length"): buang kalimat yang menggantung, sisakan kalimat utuh. */
export function trimCut(raw: string): string {
  const s = raw.trimEnd();
  const at = Math.max(s.lastIndexOf(". "), s.lastIndexOf("! "), s.lastIndexOf("? "), s.lastIndexOf(".\n"), s.lastIndexOf("!\n"), s.lastIndexOf("?\n"));
  if (at >= s.length * 0.2 && at > 0) return s.slice(0, at + 1);
  return /[.!?)]$/.test(s) ? s : s + "…";
}
