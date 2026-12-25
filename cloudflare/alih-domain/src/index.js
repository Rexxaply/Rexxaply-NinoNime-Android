/**
 * Alih domain: ninokuu.site → ninokuu.id (juga www. dan ninonime.). Alamat selebihnya tetap sama, jadi tautan verifikasi, reset password,
 * update, dan profil dari aplikasi lama tetap sampai. Bagian sesudah # (token Supabase) dibawa sendiri oleh browser dan tidak pernah lewat sini.
 * Tidak menyentuh stiker/musik/asset/upload/musik-api: subdomain itu punya alamatnya sendiri.
 */
const HOSTS = { "ninokuu.site": "ninokuu.id", "www.ninokuu.site": "ninokuu.id", "ninonime.ninokuu.site": "ninonime.ninokuu.id" };
const LINKS = "/.well-known/assetlinks.json";

export default {
  async fetch(request) {
    const url = new URL(request.url);
    const to = HOSTS[url.hostname];
    if (!to) return new Response("Tidak ditemukan", { status: 404 });
    // Android menolak bukti kepemilikan tautan yang dialihkan, jadi isinya dijawab langsung dari sini
    if (url.pathname === LINKS) {
      const r = await fetch(`https://${to}${LINKS}`);
      return new Response(r.body, { status: r.status, headers: { "content-type": "application/json", "cache-control": "public, max-age=3600" } });
    }
    // 1 jam saja di cache browser, supaya mudah dibatalkan bila perlu
    return new Response(null, { status: 301, headers: { location: `https://${to}${url.pathname}${url.search}`, "cache-control": "public, max-age=3600" } });
  },
};
