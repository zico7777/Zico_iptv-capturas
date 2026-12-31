package com.zico.iptv

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Minimal Stremio addon protocol client: manifest, catalog and stream resources. */
class StremioAddonClient {
    private fun get(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000; connection.readTimeout = 20000
        connection.setRequestProperty("User-Agent", HttpDefaults.USER_AGENT)
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("El addon respondió HTTP $code")
            return JSONObject(body)
        } finally { connection.disconnect() }
    }
    private fun endpoint(base: String, resource: String, type: String, id: String, extra: String? = null): String {
        val clean = base.trim().trimEnd('/')
        val suffix = if (clean.endsWith("/manifest.json")) clean.removeSuffix("/manifest.json") else clean
        val encoded = URLEncoder.encode(id, "UTF-8")
        return "$suffix/$resource/$type/$encoded${if (extra.isNullOrBlank()) "" else "/${URLEncoder.encode(extra, "UTF-8")}"}.json"
    }
    fun manifest(manifestUrl: String): StremioAddon {
        require(manifestUrl.startsWith("https://") || manifestUrl.startsWith("http://")) { "La URL del addon debe ser HTTP(S)." }
        val clean = manifestUrl.trim().trimEnd('/')
        val url = if (clean.endsWith("manifest.json")) clean else "$clean/manifest.json"
        val o = get(url)
        val id = o.optString("id").ifBlank { url }
        val types = o.optJSONArray("types")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        val resources = o.optJSONArray("resources")?.let { a -> (0 until a.length()).map { i -> val v=a.opt(i); if (v is JSONObject) v.optString("name") else v.toString() } }.orEmpty()
        val catalogs = mutableListOf<AddonCatalog>()
        o.optJSONArray("catalogs")?.let { a -> for (i in 0 until a.length()) { val c=a.optJSONObject(i) ?: continue; catalogs += AddonCatalog(c.optString("type"), c.optString("id"), c.optString("name", c.optString("id"))) } }
        return StremioAddon(id, o.optString("name", id), o.optString("version"), o.optString("description"), url, types, catalogs, resources)
    }
    fun catalogs(addon: StremioAddon, type: String): List<AddonMeta> {
        val out = mutableListOf<AddonMeta>()
        val accepted = when (type) { "tv" -> setOf("tv", "channel", "sports"); "channel" -> setOf("channel", "tv", "sports"); "sports" -> setOf("sports", "tv", "channel"); else -> setOf(type) }
        addon.catalogs.filter { it.type in accepted }.forEach { c ->
            val o = get(endpoint(addon.baseUrl, "catalog", c.type, c.id))
            o.optJSONArray("metas")?.let { a -> for (i in 0 until a.length()) { val m=a.optJSONObject(i) ?: continue; out += meta(m, c.type) } }
        }
        return out.distinctBy { it.id }
    }
    fun search(addon: StremioAddon, type: String, catalogId: String, query: String): List<AddonMeta> {
        val clean = addon.baseUrl.trim().trimEnd('/')
        val suffix = if (clean.endsWith("/manifest.json")) clean.removeSuffix("/manifest.json") else clean
        val catalogType = addon.catalogs.firstOrNull { it.id == catalogId }?.type ?: type
        val url = "$suffix/catalog/$catalogType/${URLEncoder.encode(catalogId, "UTF-8")}/search=${URLEncoder.encode(query, "UTF-8")}.json"
        val o = get(url); val out = mutableListOf<AddonMeta>()
        o.optJSONArray("metas")?.let { a -> for (i in 0 until a.length()) { val m=a.optJSONObject(i) ?: continue; out += meta(m, type) } }
        return out
    }
    private fun meta(m: JSONObject, fallbackType: String): AddonMeta {
        val videos = mutableListOf<AddonEpisode>()
        m.optJSONArray("videos")?.let { a ->
            for (i in 0 until a.length()) {
                val v = a.optJSONObject(i) ?: continue
                val season = v.optInt("season")
                val episode = v.optInt("episode")
                val episodeId = v.optString("id").ifBlank { "${m.optString("id")}:$season:$episode" }
                videos += AddonEpisode(episodeId, v.optString("title", "Temporada $season · Episodio $episode"), season, episode)
            }
        }
        return AddonMeta(m.optString("id"), m.optString("type", fallbackType), m.optString("name", "Sin título"), m.optString("poster"), m.optString("description"), m.optString("year"), videos)
    }

    fun metadata(addon: StremioAddon, item: AddonMeta): AddonMeta? {
        if (addon.resources.isNotEmpty() && "meta" !in addon.resources) return null
        val response = get(endpoint(addon.baseUrl, "meta", item.type, item.id))
        val obj = response.optJSONObject("meta") ?: return null
        return meta(obj, item.type)
    }

    fun streams(addon: StremioAddon, item: AddonMeta): List<AddonStream> {
        val o = get(endpoint(addon.baseUrl, "stream", item.type, item.id))
        val out = mutableListOf<AddonStream>()
        o.optJSONArray("streams")?.let { a -> for (i in 0 until a.length()) { val s=a.optJSONObject(i) ?: continue; val url=s.optString("url"); if (url.startsWith("https://") || url.startsWith("http://")) out += AddonStream(s.optString("name", "Fuente"), s.optString("title", s.optString("name", "Reproducir")), url) } }
        return out
    }
}
