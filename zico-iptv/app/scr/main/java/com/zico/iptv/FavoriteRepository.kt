package com.zico.iptv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class FavoriteChannel(
    val providerId: String,
    val providerName: String,
    val name: String,
    val url: String,
    val category: String = "",
    val logo: String? = null,
    val tvgId: String? = null
)

/** Favoritos locales cifrados; la URL puede contener credenciales del proveedor. */
class FavoriteRepository(context: Context) {
    private val prefs = context.getSharedPreferences("zico_favorites", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<FavoriteChannel> = runCatching {
        val encrypted = prefs.getString("items_secure", null) ?: return emptyList()
        val array = JSONArray(SecretStore.decrypt(encrypted))
        (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                FavoriteChannel(
                    providerId = item.getString("providerId"),
                    providerName = item.getString("providerName"),
                    name = item.getString("name"),
                    url = item.getString("url"),
                    category = item.optString("category"),
                    logo = item.optString("logo").ifBlank { null },
                    tvgId = item.optString("tvgId").ifBlank { null }
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun contains(providerId: String, url: String): Boolean =
        all().any { it.providerId == providerId && it.url == url }

    @Synchronized
    fun toggle(provider: Provider, channel: StreamSource): Boolean {
        val current = all().toMutableList()
        val existing = current.indexOfFirst { it.providerId == provider.id && it.url == channel.url }
        val added: Boolean
        if (existing >= 0) {
            current.removeAt(existing)
            added = false
        } else {
            current += FavoriteChannel(provider.id, provider.name, channel.name, channel.url,
                channel.category, channel.logo, channel.tvgId)
            added = true
        }
        persist(current)
        return added
    }

    @Synchronized
    fun remove(providerId: String, url: String) {
        persist(all().filterNot { it.providerId == providerId && it.url == url })
    }

    @Synchronized
    fun removeProvider(providerId: String) {
        persist(all().filterNot { it.providerId == providerId })
    }

    @Synchronized
    private fun persist(items: List<FavoriteChannel>) {
        val array = JSONArray()
        items.forEach { favorite ->
            array.put(JSONObject().apply {
                put("providerId", favorite.providerId)
                put("providerName", favorite.providerName)
                put("name", favorite.name)
                put("url", favorite.url)
                put("category", favorite.category)
                put("logo", favorite.logo ?: "")
                put("tvgId", favorite.tvgId ?: "")
            })
        }
        prefs.edit().putString("items_secure", SecretStore.encrypt(array.toString())).apply()
    }
}
