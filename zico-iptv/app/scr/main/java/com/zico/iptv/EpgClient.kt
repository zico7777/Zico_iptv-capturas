package com.zico.iptv

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Lector XMLTV. La descarga y el parseo se ejecutan fuera del hilo principal. */
data class EpgProgram(
    val channelId: String,
    val title: String,
    val description: String,
    val startUtcMillis: Long,
    val stopUtcMillis: Long
)

class EpgClient {
    fun load(url: String): List<EpgProgram> {
        require(url.startsWith("https://") || url.startsWith("http://")) { "La URL del EPG debe comenzar con HTTP o HTTPS." }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20000
        connection.readTimeout = 30000
        connection.setRequestProperty("User-Agent", HttpDefaults.USER_AGENT)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("No se pudo descargar el EPG (HTTP $code).")
            val parser = Xml.newPullParser()
            parser.setInput(connection.inputStream, null)
            val result = ArrayList<EpgProgram>()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.equals("programme", true)) {
                    val channel = parser.getAttributeValue(null, "channel").orEmpty()
                    val start = parseXmltvDate(parser.getAttributeValue(null, "start").orEmpty())
                    val stop = parseXmltvDate(parser.getAttributeValue(null, "stop").orEmpty())
                    var title = ""; var desc = ""
                    var depth = 1
                    while (depth > 0 && parser.next().also { event = it } != XmlPullParser.END_DOCUMENT) {
                        if (event == XmlPullParser.START_TAG) {
                            depth++
                            when (parser.name.lowercase(Locale.ROOT)) {
                                "title" -> title = parser.nextText().trim().also { depth-- }
                                "desc" -> desc = parser.nextText().trim().also { depth-- }
                            }
                        } else if (event == XmlPullParser.END_TAG) depth--
                    }
                    if (channel.isNotBlank() && title.isNotBlank() && start != null && stop != null && stop > start) {
                        result += EpgProgram(channel, title, desc, start, stop)
                    }
                }
                event = parser.next()
            }
            return result.sortedBy { it.startUtcMillis }
        } finally { connection.disconnect() }
    }

    private fun parseXmltvDate(raw: String): Long? = runCatching {
        // XMLTV normally uses yyyyMMddHHmmss plus an optional numeric timezone offset.
        val match = Regex("^(\\d{14})(?:\\s*([+-]\\d{4}))?.*$").find(raw.trim()) ?: return null
        val pattern = if (match.groupValues[2].isBlank()) "yyyyMMddHHmmss" else "yyyyMMddHHmmss Z"
        val value = if (match.groupValues[2].isBlank()) match.groupValues[1] else "${match.groupValues[1]} ${match.groupValues[2]}"
        SimpleDateFormat(pattern, Locale.US).apply { isLenient = false; timeZone = TimeZone.getTimeZone("UTC") }.parse(value)?.time
    }.getOrNull()
}
