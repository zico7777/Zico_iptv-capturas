package com.zico.iptv

data class StremioAddon(
    val id: String,
    val name: String,
    val version: String = "",
    val description: String = "",
    val baseUrl: String,
    val types: List<String> = emptyList(),
    val catalogs: List<AddonCatalog> = emptyList(),
    val resources: List<String> = emptyList()
)

data class AddonCatalog(val type: String, val id: String, val name: String)
data class AddonMeta(val id: String, val type: String, val name: String, val poster: String = "", val description: String = "", val year: String = "", val videos: List<AddonEpisode> = emptyList())
data class AddonEpisode(val id: String, val title: String, val season: Int, val episode: Int)
data class AddonStream(val name: String, val title: String, val url: String)
