// Kirim push "pembaruan NinoNime" ke FCM topic (FCM HTTP v1). Dipanggil dari .github/workflows/apk.yml setelah rilis main atau dev terbit.
// Tanpa dependensi npm: hanya modul bawaan Node 18+.
// Env: FCM_SERVICE_ACCOUNT_JSON (isi file JSON akun layanan Firebase), FCM_TOPIC, NOTIFY_VERSION, NOTIFY_BODY, NOTIFY_URL.
import { createSign } from 'node:crypto';

const raw = (process.env.FCM_SERVICE_ACCOUNT_JSON || '').trim();
if (!raw) { console.log('::warning::FCM_SERVICE_ACCOUNT_JSON kosong, push update dilewati.'); process.exit(0); }

let sa;
try { sa = JSON.parse(raw); } catch { console.log('::warning::FCM_SERVICE_ACCOUNT_JSON bukan JSON yang valid, push update dilewati.'); process.exit(0); }
if (!sa.client_email || !sa.private_key || !sa.project_id) { console.log('::warning::Akun layanan FCM tidak lengkap, push update dilewati.'); process.exit(0); }

const topic = process.env.FCM_TOPIC || 'ninonime_updates';
const version = (process.env.NOTIFY_VERSION || '').trim();
// NOTIFY_SUFFIX (mis. "Klik untuk update") selalu ditaruh di akhir pada baris baru dan tidak ikut terpotong.
const suffix = (process.env.NOTIFY_SUFFIX || '').trim().slice(0, 60);
const base = (process.env.NOTIFY_BODY || 'Versi terbaru sudah tersedia.').trim().slice(0, 300 - (suffix ? suffix.length + 1 : 0)).trim();
const body = suffix ? `${base}\n${suffix}` : base;
// `url` hanya dibaca aplikasi lama yang belum bisa memperbarui dirinya (main 2.1.2 ke bawah): ketukannya membuka halaman unduhan.
// Tetap domain lama: aplikasi itu hanya mau membuka tautan ninokuu.site, dan alamatnya dialihkan ke ninokuu.id (cloudflare/alih-domain).
// Aplikasi yang sudah bisa mengabaikannya dan membuka penawaran pembaruan di dalam aplikasi. NOTIFY_URL= (kosong) → tanpa tautan (dev).
const url = process.env.NOTIFY_URL ?? 'https://ninokuu.site/ninonime/update/';
const name = (process.env.NOTIFY_NAME || 'NinoNime').trim();
if (!/^\d+(\.\d+)*(-dev)?$/.test(version)) { console.log('::warning::Versi tidak valid, push update dilewati.'); process.exit(0); }

const b64 = (x) => Buffer.from(x).toString('base64url');
try {
  const now = Math.floor(Date.now() / 1000);
  const head = b64(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claim = b64(JSON.stringify({ iss: sa.client_email, scope: 'https://www.googleapis.com/auth/firebase.messaging', aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3300 }));
  const sig = createSign('RSA-SHA256').update(`${head}.${claim}`).sign(sa.private_key, 'base64url');
  const tr = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: `${head}.${claim}.${sig}` }),
  });
  const tj = await tr.json();
  if (!tj.access_token) { console.log(`::warning::Login FCM gagal (${tr.status}), push update dilewati.`); process.exit(0); }

  const r = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
    method: 'POST', headers: { authorization: `Bearer ${tj.access_token}`, 'content-type': 'application/json' },
    body: JSON.stringify({ message: { topic, android: { priority: 'HIGH' }, data: { kind: 'update', title: `${name} ${version.replace('-dev', '')} tersedia`, body, url, version } } }),
  });
  if (r.ok) console.log(`Push update ${version} terkirim ke topic ${topic}.`);
  else console.log(`::warning::Kirim FCM gagal (${r.status}): ${(await r.text()).slice(0, 200)}`);
} catch (e) {
  console.log(`::warning::Push update dilewati: ${String(e).slice(0, 160)}`);
}
