package com.ninonime.desktop.player

import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.VideoStream

/** Asal daftar server; diganti dengan contoh saat uji. */
interface StreamSource {
    suspend fun streams(a: Anime, n: Int, info: EpInfo?): List<VideoStream>
    /** Server susulan yang pencariannya lebih lama (Drama & Film). */
    suspend fun more(a: Anime, n: Int, info: EpInfo?): List<VideoStream> = emptyList()
}

internal object LiveStreams : StreamSource {
    override suspend fun streams(a: Anime, n: Int, info: EpInfo?) = SourceRegistry.streams(a, n, info)
    override suspend fun more(a: Anime, n: Int, info: EpInfo?) = SourceRegistry.extraStreams(a, n, info)
}
