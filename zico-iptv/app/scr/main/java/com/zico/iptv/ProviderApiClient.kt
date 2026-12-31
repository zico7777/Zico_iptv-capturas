package com.zico.iptv

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Cliente de listas M3U y API Xtream Codes. Solo consume fuentes proporcionadas por el usuario. */
class ProviderApiClient {
    fun loadLive(provider: Provider): List<StreamSource> = when (provider.type) {
        ProviderType.M3U -> loadM3u(provider.serverUrl)
        ProviderType.XTREAM -> loadXtream(provider)
    }

    fun episodeUrl(provider: Provider, episode: SeriesEpisode): String =
        "${provider.serverUrl.trimEnd('/')}/series/${pathEnc(provider.username.orEmpty())}/${pathEnc(provider.password.orEmpty())}/${episode.id}.${episode.extension}"

    private fun apiUrl(provider: Provider, action: String, vararg extra: Pair<String, String>): String {
        val query = buildList {
            add("username=${enc(provider.username.orEmpty())}")
            add("password=${enc(provider.password.orEmpty())}")
            add("action=${enc(action)}")
            extra.forEach { (key, value) -> add("${enc(key)}=${enc(value)}") }
        }.joinToString("&")
        return "${provider.serverUrl.trimEnd('/')}/player_api.php?$query"
    }

    private fun request(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000; connection.readTimeout = 20000
        connection.setRequestProperty("User-Agent", HttpDefaults.USER_AGENT)
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("El servidor respondió HTTP $code")
            return body
        } finally { connection.disconnect() }
    }

    private fun loadM3u(url: String): List<StreamSource> {
        val text = request(url)
        val result = mutableListOf<StreamSource>()
        var name = "Canal"; var group = ""; var logo: String? = null; var tvgId: String? = null
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("#EXTINF", true)) {
                name = displayName(line).ifBlank { "Canal" }
                group = Regex("group-title=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1).orEmpty()
                logo = Regex("tvg-logo=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)
                tvgId = Regex("tvg-id=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)
            } else if (line.isNotEmpty() && !line.startsWith("#") && (line.startsWith("http://") || line.startsWith("https://"))) {
                // M3U is treated as live TV only. Common VOD group labels are intentionally excluded.
                val vodGroup = Regex("(^|[^a-z])(movie|movies|pelicula|peliculas|film|films|series|serie|tv shows|vod|video on demand)([^a-z]|$)", RegexOption.IGNORE_CASE).containsMatchIn(group)
                val vodName = Regex("\\.(mkv|avi|mp4|mov|wmv)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(line)
                if (!vodGroup && !vodName) result += StreamSource(name, line, group, logo, tvgId)
                name = "Canal"; group = ""; logo = null; tvgId = null
            }
        }
        if (result.isEmpty()) throw IllegalStateException("No se encontraron canales en la lista M3U.")
        return result
    }

    private fun loadXtream(p: Provider): List<StreamSource> {
        val base = p.serverUrl.trimEnd('/')
        val user = enc(p.username.orEmpty()); val pass = enc(p.password.orEmpty())
        require(user.isNotBlank() && pass.isNotBlank()) { "Xtream Codes necesita usuario y contraseña." }
        val categories = runCatching {
            val values = JSONArray(request("$base/player_api.php?username=$user&password=$pass&action=get_live_categories"))
            buildMap<String, String> { for (i in 0 until values.length()) { val item = values.getJSONObject(i); put(item.optString("category_id"), item.optString("category_name")) } }
        }.getOrDefault(emptyMap())
        val json = JSONArray(request("$base/player_api.php?username=$user&password=$pass&action=get_live_streams"))
        return (0 until json.length()).mapNotNull { i -> runCatching {
            val item = json.getJSONObject(i)
            val id = item.getString("stream_id")
            val ext = item.optString("container_extension").ifBlank { "ts" }
            val category = item.optString("category_name").ifBlank { categories[item.optString("category_id")].orEmpty() }
            StreamSource(item.optString("name", "Canal $id"),
                "$base/live/${pathEnc(p.username.orEmpty())}/${pathEnc(p.password.orEmpty())}/$id.$ext",
                category, item.optString("stream_icon").ifBlank { null }, item.optString("epg_channel_id").ifBlank { null })
        }.getOrNull() }
    }
    /** Separa el nombre visible en la primera coma que no esté dentro de comillas. */
    private fun displayName(extinf: String): String {
        var quoted = false
        for (i in extinf.indices) {
            if (extinf[i] == '\"') quoted = !quoted
            else if (extinf[i] == ',' && !quoted) return extinf.substring(i + 1).trim()
        }
        return "Canal"
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun pathEnc(value: String) = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
