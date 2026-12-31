package com.zico.iptv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Caché persistente comprimida por URL de guía. Se escribe de forma atómica. */
class EpgCache(context: Context) {
    private val directory = File(context.cacheDir, "epg").apply { mkdirs() }

    data class Entry(val programs: List<EpgProgram>, val savedAt: Long)

    fun read(url: String): Entry? = runCatching {
        val file = cacheFile(url)
        if (!file.isFile) return null
        GZIPInputStream(BufferedInputStream(FileInputStream(file))).bufferedReader(Charsets.UTF_8).use { reader ->
            val root = JSONObject(reader.readText())
            val items = root.getJSONArray("programs")
            val programs = ArrayList<EpgProgram>(items.length())
            for (i in 0 until items.length()) {
                val o = items.getJSONObject(i)
                programs += EpgProgram(o.getString("channelId"), o.getString("title"), o.optString("description"),
                    o.getLong("start"), o.getLong("stop"))
            }
            Entry(programs, root.getLong("savedAt"))
        }
    }.getOrNull()

    fun write(url: String, programs: List<EpgProgram>, savedAt: Long = System.currentTimeMillis()) {
        val target = cacheFile(url)
        val temp = File(directory, target.name + ".tmp")
        val root = JSONObject().put("savedAt", savedAt)
        val items = JSONArray()
        programs.forEach { p -> items.put(JSONObject().apply {
            put("channelId", p.channelId); put("title", p.title); put("description", p.description)
            put("start", p.startUtcMillis); put("stop", p.stopUtcMillis)
        }) }
        root.put("programs", items)
        GZIPOutputStream(BufferedOutputStream(FileOutputStream(temp))).bufferedWriter(Charsets.UTF_8).use { it.write(root.toString()) }
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "No se pudo guardar la caché EPG." }
        }
    }

    fun isFresh(entry: Entry, maxAgeMillis: Long = DEFAULT_TTL): Boolean =
        System.currentTimeMillis() - entry.savedAt in 0..maxAgeMillis

    private fun cacheFile(url: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        val key = digest.joinToString("") { "%02x".format(it) }
        return File(directory, "$key.json.gz")
    }

    companion object { const val DEFAULT_TTL = 6L * 60L * 60L * 1000L }
}
