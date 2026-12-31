package com.zico.iptv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Guarda el catálogo completo cifrado con Android Keystore. */
class ProviderRepository(context: Context) {
    private val prefs = context.getSharedPreferences("zico_providers", Context.MODE_PRIVATE)

    @Synchronized fun all(): List<Provider> = runCatching {
        val encrypted = prefs.getString("items_secure", null)
        val raw = when {
            encrypted != null -> SecretStore.decrypt(encrypted)
            else -> prefs.getString("items", "[]") ?: "[]" // migración de la versión inicial
        }
        val result = JSONArray(raw).let { array -> (0 until array.length()).mapNotNull { i ->
            runCatching {
                val o = array.getJSONObject(i)
                Provider(o.getString("id"), o.getString("name"), ProviderType.valueOf(o.getString("type")),
                    o.getString("serverUrl"), o.optString("username").ifBlank { null },
                    o.optString("password").ifBlank { null }, o.optString("epgUrl").ifBlank { null })
            }.getOrNull()
        } }
        if (encrypted == null) persist(result)
        result
    }.getOrDefault(emptyList())

    @Synchronized private fun persist(list: List<Provider>) {
        val array = JSONArray()
        list.forEach { p -> array.put(JSONObject().apply {
            put("id", p.id); put("name", p.name); put("type", p.type.name); put("serverUrl", p.serverUrl)
            put("username", p.username ?: ""); put("password", p.password ?: ""); put("epgUrl", p.epgUrl ?: "")
        }) }
        prefs.edit().putString("items_secure", SecretStore.encrypt(array.toString())).remove("items").apply()
    }
    @Synchronized fun save(provider: Provider) = persist(all().filterNot { it.id == provider.id } + provider)
    @Synchronized fun remove(id: String) { persist(all().filterNot { it.id == id }); if (prefs.getString("last_used", null) == id) prefs.edit().remove("last_used").apply() }
    fun setLastUsed(id: String) { prefs.edit().putString("last_used", id).apply() }
    fun lastUsed(): Provider? = all().firstOrNull { it.id == prefs.getString("last_used", null) }
    companion object { fun newId() = UUID.randomUUID().toString() }
}
