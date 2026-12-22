package com.ninonime.app.data

const val SRC_DEMO_MATURE = "demo-mature"

/** Aplikasi PC tidak memuat folder 18+: sakelarnya selalu mati, jadi [com.ninonime.app.data.source.SourceRegistry] tidak pernah memanggil sumbernya. */
object MatureMode {
    val show: Boolean get() = false
    val DEMO: List<Anime> get() = emptyList()
    fun has(id: Int) = false
}
object MatureLib { fun open(id: Int) = Unit }
