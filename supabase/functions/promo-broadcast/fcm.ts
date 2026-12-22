// FCM HTTP v1 tanpa dependensi (WebCrypto): token OAuth dari akun layanan Firebase + kirim ke topic.
// Rahasia akun layanan hanya dibaca dari env server (FCM_SERVICE_ACCOUNT_JSON), tidak pernah dicatat/dikembalikan.

const b64u = (x: ArrayBuffer | string) =>
  btoa(typeof x === "string" ? x : String.fromCharCode(...new Uint8Array(x))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

export function pemToDer(pem: string): Uint8Array {
  const b = pem.replace(/-----(BEGIN|END) [A-Z ]+-----/g, "").replace(/\s+/g, "");
  return Uint8Array.from(atob(b), (c) => c.charCodeAt(0));
}

export interface ServiceAccount { client_email: string; private_key: string; project_id: string }

export function parseServiceAccount(raw: string | undefined): ServiceAccount | null {
  try {
    const j = JSON.parse((raw ?? "").trim());
    return j.client_email && j.private_key && j.project_id ? j : null;
  } catch { return null; }
}

/** JWT RS256 untuk menukar token akses Google. */
export async function makeJwt(sa: ServiceAccount, now = Math.floor(Date.now() / 1000)): Promise<string> {
  const head = b64u(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = b64u(JSON.stringify({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3300,
  }));
  const key = await crypto.subtle.importKey("pkcs8", pemToDer(sa.private_key), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${head}.${claim}`));
  return `${head}.${claim}.${b64u(sig)}`;
}

export async function accessToken(sa: ServiceAccount): Promise<string | null> {
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: await makeJwt(sa) }),
  });
  const j = await r.json().catch(() => ({}));
  return j.access_token ?? null;
}

/** Kirim pesan data ke satu topic. Pesan data (bukan notification) → aplikasi sendiri yang menampilkan lewat saluran notifikasi bertingkat tinggi. */
export async function sendToTopic(sa: ServiceAccount, token: string, topic: string, data: Record<string, string>): Promise<boolean> {
  const r = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
    method: "POST", headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
    body: JSON.stringify({ message: { topic, android: { priority: "HIGH" }, data } }),
  });
  return r.ok;
}
