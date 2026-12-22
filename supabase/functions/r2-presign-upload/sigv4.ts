// AWS Signature V4 untuk URL bertanda tangan (presigned) — dipakai Cloudflare R2 (kompatibel S3). Tanpa dependensi: hanya WebCrypto.
// Diuji terhadap contoh resmi dokumentasi AWS di test.mjs.

const enc = new TextEncoder();
const hex = (b: ArrayBuffer) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");

async function hmac(key: ArrayBuffer | Uint8Array, data: string): Promise<ArrayBuffer> {
  const k = await crypto.subtle.importKey("raw", key, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return crypto.subtle.sign("HMAC", k, enc.encode(data));
}
async function sha256Hex(s: string): Promise<string> {
  return hex(await crypto.subtle.digest("SHA-256", enc.encode(s)));
}

/** Pengodean URI ala AWS: semua selain A-Z a-z 0-9 - _ . ~ dikodekan (termasuk ! ' ( ) *). */
export function awsEncode(s: string): string {
  return encodeURIComponent(s).replace(/[!'()*]/g, (c) => "%" + c.charCodeAt(0).toString(16).toUpperCase());
}
/** Path: tiap segmen dikodekan, garis miring dipertahankan. */
export function awsPath(p: string): string {
  return p.split("/").map(awsEncode).join("/");
}

export interface PresignInput {
  method: string;                     // "PUT" | "GET" ...
  host: string;                       // mis. <account>.r2.cloudflarestorage.com
  path: string;                       // mis. /bucket/cosmetics/regular/a_anim.webp (belum dikodekan)
  region: string;                     // R2: "auto"
  service?: string;                   // default "s3"
  accessKeyId: string;
  secretAccessKey: string;
  expires: number;                    // detik (1..604800)
  headers?: Record<string, string>;   // header yang ikut ditandatangani (selain host), mis. content-type, content-length
  now?: Date;
}

export async function presignUrl(i: PresignInput): Promise<string> {
  const service = i.service ?? "s3";
  const d = (i.now ?? new Date()).toISOString().replace(/[-:]/g, "").replace(/\.\d{3}/, ""); // 20130524T000000Z
  const day = d.slice(0, 8);
  const scope = `${day}/${i.region}/${service}/aws4_request`;

  const hdrs: Record<string, string> = { host: i.host };
  for (const [k, v] of Object.entries(i.headers ?? {})) hdrs[k.toLowerCase()] = String(v).trim().replace(/\s+/g, " ");
  const names = Object.keys(hdrs).sort();
  const signedHeaders = names.join(";");

  const q: Record<string, string> = {
    "X-Amz-Algorithm": "AWS4-HMAC-SHA256",
    "X-Amz-Credential": `${i.accessKeyId}/${scope}`,
    "X-Amz-Date": d,
    "X-Amz-Expires": String(i.expires),
    "X-Amz-SignedHeaders": signedHeaders,
  };
  const query = Object.keys(q).sort().map((k) => `${awsEncode(k)}=${awsEncode(q[k])}`).join("&");
  const canonical = [
    i.method.toUpperCase(),
    awsPath(i.path),
    query,
    names.map((n) => `${n}:${hdrs[n]}\n`).join(""),
    signedHeaders,
    "UNSIGNED-PAYLOAD",
  ].join("\n");
  const toSign = ["AWS4-HMAC-SHA256", d, scope, await sha256Hex(canonical)].join("\n");

  let k = await hmac(enc.encode("AWS4" + i.secretAccessKey), day);
  k = await hmac(k, i.region);
  k = await hmac(k, service);
  k = await hmac(k, "aws4_request");
  const sig = hex(await hmac(k, toSign));
  return `https://${i.host}${awsPath(i.path)}?${query}&X-Amz-Signature=${sig}`;
}
