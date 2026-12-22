package com.ninonime.app.data

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Tautan bagikan profil memakai kode acak (supabase/nn-share-code.sql), bukan UID akun: https://ninokuu.site/ninonime/u/<kode>. */
object ShareLink {
    val CODE = Regex("^[0-9a-f]{12}$")
    fun url(code: String) = "https://ninokuu.site/ninonime/u/$code"

    /** Kode bagikan milik [uid] (dibuat server bila belum ada); null bila gagal. */
    suspend fun code(uid: String): String? =
        try { (Supa.rpc("nn_share_code", buildJsonObject { put("p_uid", uid) }) as? JsonPrimitive)?.contentOrNull?.takeIf { CODE.matches(it) } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }

    /** Tukar kode dari tautan menjadi UID; null bila tidak sah. */
    suspend fun resolve(code: String): String? =
        try { (Supa.rpc("nn_profile_by_code", buildJsonObject { put("p_code", code) }) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
}
