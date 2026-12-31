package com.zico.iptv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Stores only addon manifest URLs. No media files are downloaded or cached. */
class AddonRepository(context: Context) {
    private val prefs = context.getSharedPreferences("zico_addons", Context.MODE_PRIVATE)
    @Synchronized fun all(): List<StremioAddon> = runCatching {
        val a = JSONArray(prefs.getString("addons", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val catalogsJson = o.optJSONArray("catalogs") ?: JSONArray()
            val catalogs = (0 until catalogsJson.length()).mapNotNull { j -> catalogsJson.optJSONObject(j)?.let { AddonCatalog(it.optString("type"), it.optString("id"), it.optString("name")) } }
            StremioAddon(o.getString("id"), o.getString("name"), o.optString("version"), o.optString("description"), o.getString("baseUrl"), o.optString("types").split(',').filter { it.isNotBlank() }, catalogs, o.optString("resources").split(',').filter { it.isNotBlank() })
        }
    }.getOrDefault(emptyList())
    private fun toJson(x: StremioAddon): JSONObject {
        val c = JSONArray()
        x.catalogs.forEach { c.put(JSONObject().put("type", it.type).put("id", it.id).put("name", it.name)) }
        return JSONObject().put("id", x.id).put("name", x.name).put("version", x.version)
            .put("description", x.description).put("baseUrl", x.baseUrl)
            .put("types", x.types.joinToString(",")).put("resources", x.resources.joinToString(","))
            .put("catalogs", c)
    }

    @Synchronized fun save(addon: StremioAddon) {
        val list = all().filterNot { it.id == addon.id || it.baseUrl == addon.baseUrl }.toMutableList()
        list += addon
        val a = JSONArray()
        list.forEach { a.put(toJson(it)) }
        prefs.edit().putString("addons", a.toString()).apply()
    }

    @Synchronized fun remove(id: String) {
        val a = JSONArray()
        all().filterNot { it.id == id }.forEach { a.put(toJson(it)) }
        prefs.edit().putString("addons", a.toString()).apply()
    }
}
