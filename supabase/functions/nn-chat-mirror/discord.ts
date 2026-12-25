// Formatter payload Discord Webhook untuk mirror Chat Publik (murni, tanpa Deno/jaringan; diuji di Node: node --experimental-strip-types test.mjs).
// Aturan keamanan: allowed_mentions.parse = [] (tidak ada ping apa pun), embed link dimatikan (flags 4), markdown & mention dinetralkan,
// panjang konten ≤ 1900 (batas Discord 2000), username ≤ 80 dan bebas kata yang ditolak Discord.

export const MAX_CONTENT = 1900;
export const MAX_NAME = 80;
const ZWSP = "\u200B";

export interface MirrorMsg {
  name?: string | null;
  avatar?: string | null;          // path di bucket publik `avatars`
  body?: string | null;
  is_bot?: boolean;
  sticker?: boolean;
  image?: boolean;
  reply_name?: string | null;
  reply_body?: string | null;
}
export interface DiscordPayload {
  username: string;
  avatar_url?: string;
  content: string;
  allowed_mentions: { parse: never[] };
  flags: number;
}

// eslint-disable-next-line no-control-regex
const CTRL = /[\u0000-\u0008\u000B-\u001F\u007F\u200B-\u200F\u202A-\u202E\u2066-\u2069]/g;

/** Netralkan markdown & mention: backslash-escape karakter markdown, sisipkan ZWSP setelah '@' dan '#'. */
export function escapeText(s: string): string {
  return s.replace(CTRL, " ").replace(/\r/g, "")
    .replace(/[\\*_~`|>[\]()<#]/g, (c) => "\\" + c)
    .replace(/@/g, "@" + ZWSP);
}

function clip(s: string, max: number): string {
  const cps = Array.from(s);
  return cps.length <= max ? s : cps.slice(0, max - 1).join("").trimEnd() + "…";
}

/** Nama webhook: tanpa kata yang ditolak Discord ("discord", "clyde"), tanpa @ # : ```, 1–80 karakter; bot diberi imbuhan [BOT]. */
export function formatUsername(name: string | null | undefined, isBot: boolean): string {
  let n = (name ?? "").replace(CTRL, " ").replace(/[@#:`]/g, "").replace(/\s+/g, " ").trim();
  n = n.replace(/(dis)(cord)/gi, "$1·$2").replace(/(cly)(de)/gi, "$1·$2").replace(/(every)(one)/gi, "$1·$2").replace(/\b(he)(re)\b/gi, "$1·$2");
  if (!n) n = "pengguna";
  const prefix = isBot ? "[BOT] " : "";
  return prefix + clip(n, MAX_NAME - prefix.length);
}

/** Avatar GIF di R2 (Worker stiker): alamat penuh, hanya bentuk resmi ini yang diterima. */
const R2_AVATAR = /^https:\/\/stiker\.ninokuu\.(?:id|site)\/a\/[0-9a-f-]{36}\/[0-9a-f-]{36}\.gif$/;

/** URL avatar dari path bucket publik (atau alamat GIF R2 resmi); null bila path mencurigakan. */
export function avatarUrl(supabaseUrl: string, path: string | null | undefined): string | null {
  if (path && R2_AVATAR.test(path)) return path;
  if (!path || path.length > 200 || path.includes("..") || !/^[A-Za-z0-9_\-./]+$/.test(path)) return null;
  const base = supabaseUrl.replace(/\/+$/, "");
  if (!/^https:\/\/[a-z0-9.-]+$/i.test(base)) return null;
  return `${base}/storage/v1/object/public/avatars/${path}`;
}

/** Isi pesan: balasan (jika ada) + teks; stiker/foto diberi penanda. Selalu ≤ [MAX_CONTENT]. Kosong → "" (jangan dikirim). */
export function formatContent(m: MirrorMsg): string {
  const parts: string[] = [];
  if (m.reply_name) {
    const snippet = clip(escapeText((m.reply_body ?? "").replace(/\s+/g, " ").trim()), 80);
    parts.push(`↪ membalas ${clip(escapeText(m.reply_name.replace(/\s+/g, " ").trim()), 40)}${snippet ? ": " + snippet : ""}`);
  }
  const text = escapeText((m.body ?? "").trim());
  if (m.sticker) parts.push("*[stiker]*");
  else if (m.image) parts.push("*[foto]*" + (text ? " " + text : ""));
  else if (text) parts.push(text);
  return clip(parts.join("\n"), MAX_CONTENT);
}

export function buildPayload(m: MirrorMsg, supabaseUrl: string): DiscordPayload | null {
  const content = formatContent(m);
  if (!content.trim()) return null;
  const p: DiscordPayload = {
    username: formatUsername(m.name, !!m.is_bot),
    content,
    allowed_mentions: { parse: [] },   // WAJIB: tak ada @everyone / @here / mention pengguna & peran yang bisa berbunyi
    flags: 4,                          // SUPPRESS_EMBEDS: tautan dari pengguna tidak jadi pratinjau
  };
  const av = avatarUrl(supabaseUrl, m.avatar);
  if (av) p.avatar_url = av;
  return p;
}

/** Hanya alamat webhook Discord resmi yang dipakai; selain itu dianggap belum diisi. */
export function validWebhook(u: string | null | undefined): boolean {
  return /^https:\/\/(?:(?:canary|ptb)\.)?discord(?:app)?\.com\/api\/webhooks\/\d{5,25}\/[A-Za-z0-9_-]{20,200}$/.test((u ?? "").trim());
}
