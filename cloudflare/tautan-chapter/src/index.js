/**
 * Halaman tautan chapter komik dengan status 200: https://ninokuu.id/c/<kode>.
 *
 * GitHub Pages tidak punya berkas untuk tiap kode, jadi ia menjawab 404 lewat 404.html. Browser tetap terbuka benar, tetapi pembuat pratinjau (WhatsApp,
 * Telegram, Discord) biasanya mengabaikan halaman 404. Worker ini menjawab isi /c/index.html apa adanya; kodenya dibaca halaman itu dari alamatnya.
 */
const PATH = /^\/c\/(?:[A-Za-z0-9]{8,10}|[A-Za-z0-9_-]{16,1800})\/?$/;

export default {
  async fetch(request) {
    const url = new URL(request.url);
    if ((request.method !== "GET" && request.method !== "HEAD") || !PATH.test(url.pathname)) return fetch(request);
    const page = await fetch(new URL("/c/", url).href, { method: request.method, redirect: "manual" });
    if (page.status !== 200) return fetch(request);          // halamannya belum terpasang: jawaban semula
    const headers = new Headers(page.headers);
    headers.set("cache-control", "public, max-age=600");
    return new Response(page.body, { status: 200, headers });
  },
};
