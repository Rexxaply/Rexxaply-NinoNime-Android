package com.ninonime.app.data.source.drama

import java.util.Locale

/**
 * Aturan murni (tanpa Android/OkHttp, diuji `jvm-tests`) untuk sesi stream Pentos:
 * host CDN Pentos, cakupan token (host + jalur), dan alamat redeem yang boleh dipakai.
 *
 * Token Pentos menempel di master `…/v/<zona>/<id>/config-<n>.json?t=…`; varian & segmen bisa berada di subdomain lain
 * (g1..g8, z4) atau domain Pentos lain. Karena itu "host sama" = host identik, satu domain dasar, atau keduanya host Pentos.
 * Host di luar itu (CDN anime, situs penyerang) tidak pernah ikut menerima token walau jalurnya cocok.
 */
internal object StreamScope {
    /** Domain dasar CDN Pentos (pemutar drama/film). Judul ada di subdomain `g1`..`g8` / `z4`; redeem di `e2e.majorplay.net`. */
    val PENTOS_BASES: Set<String> = setOf(
        "majorplay.net", "wiseacademia.asia", "academiclearning.site", "akademivo.website", "aspireheightsacademy.digital",
        "careerskills.site", "classroomlearning.space", "distancelearning.space", "e-learningtips.site", "edubambu.store",
        "educationalskills.space", "educationlearning.store", "educationonlinelearning.xyz", "edusparkonline.quest",
        "eldrinlorekeeper.store", "exampreparation.space", "highereducation.online", "homeworkhelp.site",
        "horizonacademy.site", "knowledgequest.store", "languagelearning.space", "learnleapinstitute.site",
        "mindbloomcourses.website", "onlineeducation.store", "onlinestudy.online", "scholarshipeducation.online",
        "skilldevelopment.space", "skillsprouthub.space", "stemeducation.site", "studentsuccess.space", "studycourses.site",
        "tutoringskills.site",
    )

    /** Domain IDLIX yang dikenal (mirror & cadangan); domain aktif dari [DramaConfig.currentBase] ditambahkan pemanggil. */
    val IDLIX_BASES: Set<String> = setOf("idlixku.com", "idlixian.com", "idlix.com")

    private val SUB_RE = Regex("""(?:g[1-8]|z4)""")

    private fun clean(host: String?): String = host?.lowercase(Locale.ROOT)?.trim()?.trim('.').orEmpty()

    /** Dua label terakhir host (`g3.wiseacademia.asia` → `wiseacademia.asia`). */
    fun base(host: String?): String = clean(host).split('.').filter { it.isNotEmpty() }.takeLast(2).joinToString(".")

    /** Host CDN Pentos: `e2e.majorplay.net`, `*.majorplay.net`, atau `g1..g8`/`z4` di salah satu [PENTOS_BASES]. */
    fun isPentosHost(host: String?): Boolean {
        val h = clean(host)
        if (h.isEmpty()) return false
        if (h == "majorplay.net" || h.endsWith(".majorplay.net")) return true
        val parts = h.split('.')
        if (parts.size < 3) return false
        if (parts.takeLast(2).joinToString(".") !in PENTOS_BASES) return false
        return parts[parts.size - 3].matches(SUB_RE)
    }

    /** Awalan jalur sesi dari jalur master (`/v/a/b/config-1.json` → `/v/a/b/`); null bila tidak di bawah `/v/<sesuatu>/`. */
    fun prefixOf(masterPath: String): String? {
        val p = masterPath.substringBeforeLast('/') + "/"
        if (!p.startsWith("/v/") || p.length <= "/v/".length) return null
        if (p.contains("/../") || p.contains("/./")) return null
        return p
    }

    /** Host [reqHost] boleh menerima token sesi milik [sessionHost]: identik, satu domain dasar, atau keduanya host Pentos. */
    fun sameCdn(sessionHost: String, reqHost: String): Boolean {
        val a = clean(sessionHost); val b = clean(reqHost)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if (base(a).contains('.') && base(a) == base(b)) return true
        return isPentosHost(a) && isPentosHost(b)
    }

    /** Permintaan ([reqHost], [reqPath]) masuk cakupan sesi ([sessionHost], [prefix]). */
    fun covers(sessionHost: String, prefix: String, reqHost: String, reqPath: String): Boolean =
        reqPath.startsWith(prefix) && sameCdn(sessionHost, reqHost)

    /**
     * `redeemUrl` yang boleh disimpan: jalur relatif situs (`/api/...`, `watch/...`) atau https ke host Pentos / IDLIX
     * ([idlixHosts] = host aktif tambahan). Selain itu null (dibuang, redeem memakai alamat bawaan situs).
     */
    fun safeRedeem(raw: String?, idlixHosts: Collection<String> = emptyList()): String? {
        val r = raw?.trim().orEmpty()
        if (r.isEmpty() || r.any { it.isWhitespace() } || r.contains('\\')) return null
        val scheme = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""").find(r)
        if (scheme == null) return r.takeUnless { it.startsWith("//") || it.contains("..") }
        if (!r.startsWith("https://", true)) return null
        val authority = r.substring(8).substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.contains('@')) return null
        val host = authority.substringBefore(':')
        if (authority.contains(':') && authority.substringAfter(':') != "443") return null
        val b = base(host)
        val idlix = b in IDLIX_BASES || idlixHosts.any { base(it).let { x -> x.isNotEmpty() && x == b } }
        return r.takeIf { isPentosHost(host) || idlix }
    }
}
