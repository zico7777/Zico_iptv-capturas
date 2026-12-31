package com.zico.iptv

/** Formatos de conexión admitidos por Zico IPTV. */
enum class ProviderType { M3U, XTREAM }

data class Provider(
    val id: String,
    val name: String,
    val type: ProviderType,
    val serverUrl: String,
    val username: String? = null,
    val password: String? = null,
    val epgUrl: String? = null
)
