package com.zico.iptv

data class StreamSource(
    val name: String,
    val url: String,
    val category: String = "",
    val logo: String? = null,
    val tvgId: String? = null
)
