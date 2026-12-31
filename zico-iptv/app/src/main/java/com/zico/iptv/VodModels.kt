package com.zico.iptv

enum class VodKind { MOVIE, SERIES }
data class VodCategory(val id: String, val name: String)
data class VodItem(
    val id: String, val name: String, val kind: VodKind,
    val categoryId: String = "", val poster: String? = null,
    val plot: String = "", val rating: String = "", val year: String = "",
    val extension: String = "mp4", val streamUrl: String? = null
)
data class SeriesEpisode(
    val id: String, val title: String, val season: Int, val episode: Int,
    val extension: String = "mp4"
)
