package com.zico.iptv

import android.app.Activity
import android.graphics.Color
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.text.method.PasswordTransformationMethod
import android.text.method.HideReturnsTransformationMethod
import java.net.HttpURLConnection
import java.net.URL
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var repository: ProviderRepository
    private val api = ProviderApiClient()
    private val epgApi = EpgClient()
    private lateinit var epgCache: EpgCache
    private lateinit var favorites: FavoriteRepository
    private lateinit var addonRepository: AddonRepository
    private val addonClient = StremioAddonClient()
    private val io = Executors.newSingleThreadExecutor()
    private var player: ExoPlayer? = null
    private lateinit var root: LinearLayout
    private val bg = Color.rgb(8, 13, 24)
    private val panel = Color.rgb(17, 29, 48)
    private val accent = Color.rgb(0, 214, 218)
    private val muted = Color.rgb(164, 181, 201)
    private val stroke = Color.rgb(38, 78, 105)
    private var currentScreenTitle: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ProviderRepository(this)
        epgCache = EpgCache(this)
        favorites = FavoriteRepository(this)
        addonRepository = AddonRepository(this)
        repository.all().forEach { EpgRefreshWorker.schedule(this, it) }
        showHome()
    }

    private fun base(title: String, scroll: Boolean = false) {
        currentScreenTitle = title
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(22))
            setBackgroundColor(bg)
        }
        root = content
        val brand = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(12)) }
        val mark = TextView(this).apply {
            text = "Z"; textSize = 24f; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(accent); gravity = Gravity.CENTER
            background = rounded(Color.rgb(12, 42, 65), accent, 14)
        }
        brand.addView(mark, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(10) })
        val brandText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandText.addView(TextView(this).apply { text = "ZICO IPTV"; textSize = 17f; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE) })
        brandText.addView(TextView(this).apply { text = "ENTRETENIMIENTO EN STREAMING"; textSize = 9f; setTextColor(accent); letterSpacing = .12f })
        brand.addView(brandText)
        content.addView(brand)
        val heading = TextView(this).apply {
            text = title; textSize = 23f; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5), 0, dp(14))
        }
        content.addView(heading)
        if (scroll) {
            val scroller = ScrollView(this).apply { isFillViewport = true; addView(content) }
            setContentView(scroller)
        } else setContentView(content)
    }

    private fun rounded(fill: Int, border: Int = stroke, radius: Int = 14): GradientDrawable = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), border)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 15f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE); gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setPadding(dp(16), 0, dp(14), 0)
        background = rounded(panel, stroke, 13)
        stateListAnimator = null
        minHeight = dp(58)
        setOnClickListener { action() }
        root.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)).apply { bottomMargin = dp(9) })
    }

    private fun showHome() {
        // La pantalla principal debe desplazarse verticalmente para mostrar todos los accesos.
        base("ZICO IPTV", scroll = true)
        val logo = ImageView(this).apply { setImageResource(R.drawable.zico_logo); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Logo Zico IPTV" }
        root.addView(logo, LinearLayout.LayoutParams(dp(172), dp(172)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(4) })
        root.addView(TextView(this).apply {
            text = "Tu entretenimiento, en un solo lugar"; textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(6))
        })
        val last = repository.lastUsed()
        root.addView(TextView(this).apply { text = if (last == null) "Agrega un proveedor para comenzar" else "Último proveedor: ${last.name}"; textSize = 14f; setTextColor(accent); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(16)) })
        if (last != null) {
            button("▶  Cargar canales de ${last.name}") { loadChannels(last) }
        }
        button("📺  TV en vivo · Administrar proveedores") { showProviders() }
        button("🎬  Películas") { showAddonCatalog("movie") }
        button("📺  Series") { showAddonCatalog("series") }
        button("⚽ Deportes / TV en vivo") { showAddonCatalog("tv") }
        button("🧩  Administrar addons (${addonRepository.all().size})") { showAddons() }
        button("Reproducir URL directa") { showPlayer(null) }
        button("☆  Favoritos (${favorites.all().size})") { showFavorites() }
        button("EPG · Guía de programación") { repository.lastUsed()?.let { loadChannels(it) } ?: message("Primero agrega un proveedor.") }
    }

    private fun showProviders() {
        base("Proveedores", true)
        val providers = repository.all()
        if (providers.isEmpty()) root.addView(TextView(this).apply { text = "Todavía no hay proveedores guardados."; setTextColor(Color.LTGRAY); textSize = 16f })
        providers.forEach { p ->
            button("${p.name}  ·  ${p.type}") { repository.setLastUsed(p.id); loadChannels(p) }
            button("Eliminar ${p.name}") {
                repository.remove(p.id)
                favorites.removeProvider(p.id)
                EpgRefreshWorker.cancel(this, p.id)
                showProviders()
            }
        }
        button("＋ Agregar proveedor") { showAddProvider() }
        button("Volver") { showHome() }
    }

    private fun showAddProvider() {
        base("Agregar proveedor", true)
        root.addView(TextView(this).apply {
            text = "Selecciona el tipo de conexión. Los campos cambiarán según tu proveedor."
            setTextColor(Color.LTGRAY); textSize = 14f; setPadding(0, 0, 0, 12)
        })
        root.addView(TextView(this).apply { text = "Tipo de conexión"; setTextColor(accent); textSize = 14f })
        val type = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("M3U / M3U8 · Enlace de lista", "Xtream Codes · Servidor y acceso"))
            backgroundTintList = ColorStateList.valueOf(accent)
        }
        root.addView(type, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 52).apply { bottomMargin = 12 })

        val name = field("Nombre para identificar este proveedor")
        val url = field("URL completa de la lista M3U")
        val user = field("Usuario de Xtream Codes")
        val pass = field("Contraseña de Xtream Codes", password = true)
        val epg = field("URL de guía EPG XMLTV (opcional)")
        val userGroup = user.tag as ViewGroup
        val passGroup = pass.tag as ViewGroup

        fun updateConnectionFields(position: Int) {
            val xtream = position == 1
            userGroup.visibility = if (xtream) ViewGroup.VISIBLE else ViewGroup.GONE
            passGroup.visibility = if (xtream) ViewGroup.VISIBLE else ViewGroup.GONE
            url.hint = if (xtream) "URL del servidor Xtream (ej. https://servidor:puerto)" else "URL completa de la lista M3U / M3U8"
        }
        type.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) = updateConnectionFields(position)
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = updateConnectionFields(0)
        }
        updateConnectionFields(type.selectedItemPosition)

        button("Guardar proveedor") {
            val n = name.text.toString().trim()
            val u = url.text.toString().trim()
            val kind = if (type.selectedItemPosition == 1) ProviderType.XTREAM else ProviderType.M3U
            if (n.isBlank() || u.isBlank() || !(u.startsWith("https://") || u.startsWith("http://"))) {
                message("Completa el nombre y una URL HTTP(S) válida."); return@button
            }
            if (kind == ProviderType.XTREAM && (user.text.isBlank() || pass.text.isBlank())) {
                message("Xtream Codes necesita usuario y contraseña."); return@button
            }
            val p = Provider(
                ProviderRepository.newId(), n, kind, u,
                user.text.toString().trim().ifBlank { null },
                pass.text.toString().ifBlank { null },
                epg.text.toString().trim().ifBlank { null }
            )
            repository.save(p)
            repository.setLastUsed(p.id)
            EpgRefreshWorker.schedule(this, p)
            message("Proveedor guardado de forma cifrada en este dispositivo.")
            loadChannels(p)
        }
        button("← Volver a proveedores") { showProviders() }
    }

    private fun field(hintText: String, password: Boolean = false): EditText {
        val group = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val label = TextView(this).apply {
            text = hintText; setTextColor(Color.rgb(205, 218, 232)); textSize = 13f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(9), dp(2), dp(5))
        }
        val edit = EditText(this).apply {
            hint = hintText
            setHintTextColor(Color.rgb(145, 164, 184))
            setTextColor(Color.WHITE); textSize = 16f; setSingleLine(true)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.rgb(13, 25, 42), stroke, 10)
            if (password) {
                inputType = android.text.InputType.TYPE_CLASS_TEXT
                transformationMethod = PasswordTransformationMethod.getInstance()
            }
        }
        group.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (password) {
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line.addView(edit, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(7) })
            val eye = Button(this).apply {
                text = "◉"; isAllCaps = false; textSize = 19f; setTextColor(accent)
                background = rounded(Color.rgb(16, 39, 57), accent, 10)
                contentDescription = "Mostrar contraseña"
                setOnClickListener {
                    val showing = edit.transformationMethod is PasswordTransformationMethod
                    edit.transformationMethod = if (showing) HideReturnsTransformationMethod.getInstance() else PasswordTransformationMethod.getInstance()
                    edit.setSelection(edit.text?.length ?: 0)
                    contentDescription = if (showing) "Ocultar contraseña" else "Mostrar contraseña"
                }
            }
            line.addView(eye, LinearLayout.LayoutParams(dp(54), dp(52)))
            group.addView(line)
        } else {
            group.addView(edit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        }
        root.addView(group, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) })
        edit.tag = group
        return edit
    }

    private fun loadChannels(provider: Provider) {
        base("Canales · ${provider.name}")
        val status = TextView(this).apply { text = "Conectando con el proveedor…"; setTextColor(accent); textSize = 16f }
        root.addView(status)
        button("Volver al inicio") { showHome() }
        io.execute {
            val result = runCatching { api.loadLive(provider) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (result.isFailure) {
                    status.text = "No se pudo cargar la lista."; message(result.exceptionOrNull()?.message ?: "Error de conexión")
                    button("Volver a intentar") { loadChannels(provider) }
                    return@runOnUiThread
                }
                val channels = result.getOrDefault(emptyList())
                base("Canales · ${provider.name}", true)
                root.addView(TextView(this).apply { text = "${channels.size} canales encontrados"; setTextColor(accent); textSize = 15f; setPadding(0, 0, 0, 12) })
                button("▤  Abrir guía EPG") { loadEpg(provider, channels) }
                channels.forEach { channel ->
                    val isFavorite = favorites.contains(provider.id, channel.url)
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    val play = Button(this).apply {
                        text = "▶  ${channel.name}${if (channel.category.isNotBlank()) "  ·  ${channel.category}" else ""}"
                        isAllCaps = false; setTextColor(Color.WHITE); setBackgroundColor(panel)
                        setOnClickListener { showPlayer(channel.url) }
                    }
                    row.addView(play, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) })
                    val star = Button(this).apply {
                        text = if (isFavorite) "★" else "☆"
                        contentDescription = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos"
                        isAllCaps = false; setTextColor(if (isFavorite) accent else Color.WHITE); setBackgroundColor(panel)
                        setOnClickListener {
                            val added = favorites.toggle(provider, channel)
                            text = if (added) "★" else "☆"
                            setTextColor(if (added) accent else Color.WHITE)
                            contentDescription = if (added) "Quitar de favoritos" else "Añadir a favoritos"
                            message(if (added) "Añadido a favoritos" else "Eliminado de favoritos")
                        }
                    }
                    row.addView(star, LinearLayout.LayoutParams(dp(58), dp(52)))
                    root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { bottomMargin = dp(5) })
                }
                button("☆  Ver favoritos") { showFavorites() }
                button("Volver al inicio") { showHome() }
            }
        }
    }

    private fun showAddons() {
        base("Addons · Catálogos", true)
        root.addView(TextView(this).apply { text = "Conecta addons compatibles con el protocolo Stremio. Los addons aportan catálogos y enlaces de streaming; Zico no descarga películas ni episodios."; setTextColor(Color.LTGRAY); textSize = 14f; setPadding(0, 0, 0, dp(12)) })
        addonRepository.all().forEach { addon ->
            root.addView(TextView(this).apply { text = "${addon.name}  ·  ${addon.version}"; setTextColor(accent); textSize = 17f; setPadding(0, dp(8), 0, dp(4)) })
            if (addon.description.isNotBlank()) root.addView(TextView(this).apply { text = addon.description; setTextColor(Color.LTGRAY); textSize = 12f })
            button("Quitar ${addon.name}") { addonRepository.remove(addon.id); showAddons() }
        }
        button("＋ Instalar addon por URL") { showInstallAddon() }
        button("Volver al inicio") { showHome() }
    }

    private fun showInstallAddon() {
        base("Instalar addon", true)
        root.addView(TextView(this).apply { text = "Pega la URL del manifest.json de un addon compatible. Instala únicamente addons de confianza y fuentes con autorización."; setTextColor(Color.LTGRAY); textSize = 14f; setPadding(0, 0, 0, dp(10)) })
        val url = field("https://servidor-del-addon/manifest.json")
        val status = TextView(this).apply { setTextColor(accent); textSize = 13f }
        root.addView(status)
        button("Verificar e instalar") {
            val value = url.text.toString().trim()
            if (!(value.startsWith("https://") || value.startsWith("http://"))) { message("Introduce una URL HTTP(S) válida."); return@button }
            status.text = "Consultando manifest…"
            io.execute {
                val result = runCatching { addonClient.manifest(value) }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    result.onSuccess { addon -> addonRepository.save(addon); message("Addon instalado: ${addon.name}"); showAddons() }
                        .onFailure { status.text = "No se pudo instalar el addon."; message(it.message ?: "Error al consultar el addon") }
                }
            }
        }
        button("Cancelar") { showAddons() }
    }

    private fun showAddonCatalog(type: String) {
        val label = when (type) { "movie" -> "Películas"; "tv", "channel", "sports" -> "Deportes / TV en vivo"; else -> "Series" }
        base("$label · Addons", true)
        val acceptedTypes = when (type) { "tv" -> setOf("tv", "channel", "sports"); else -> setOf(type) }
        val addons = addonRepository.all().filter { it.types.isEmpty() || it.types.any { declared -> declared in acceptedTypes } || it.catalogs.any { catalog -> catalog.type in acceptedTypes } }
        if (addons.isEmpty()) {
            root.addView(TextView(this).apply { text = "Todavía no hay addons instalados que ofrezcan $label. Agrega uno desde Administrar addons."; setTextColor(Color.LTGRAY); textSize = 15f; setPadding(0, 0, 0, dp(12)) })
            button("＋ Instalar addon") { showInstallAddon() }
        } else addons.forEach { addon ->
            button("${addon.name} · Ver catálogo") { loadAddonCatalog(addon, type) }
        }
        button("Administrar addons") { showAddons() }
        button("Inicio") { showHome() }
    }

    private fun loadAddonCatalog(addon: StremioAddon, type: String, query: String? = null) {
        val label = catalogLabel(type)
        base("$label · ${addon.name}", true)
        val search = field("Buscar título")
        button("Buscar") { val q = search.text.toString().trim(); if (q.isNotBlank()) loadAddonSearch(addon, type, q) }
        val status = loadingRow("Cargando catálogos…")
        button("Volver") { showAddonCatalog(type) }
        io.execute {
            val result = runCatching { addonClient.catalogs(addon, type) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (result.isFailure) { finishLoading(status); status.text = "No se pudo consultar el catálogo."; message(result.exceptionOrNull()?.message ?: "Error del addon"); return@runOnUiThread }
                finishLoading(status)
                val metas = result.getOrDefault(emptyList())
                base("${catalogLabel(type)} · ${addon.name}", true)
                val queryField = field("Buscar título")
                button("Buscar") { val q = queryField.text.toString().trim(); if (q.isNotBlank()) loadAddonSearch(addon, type, q) }
                metas.forEach { meta -> addMetaRow(meta) { showAddonMeta(addon, meta) } }
                if (metas.isEmpty()) root.addView(TextView(this).apply { text = "El addon no devolvió elementos para este catálogo."; setTextColor(Color.LTGRAY) })
                button("Volver") { showAddonCatalog(type) }
            }
        }
    }

    private fun loadAddonSearch(addon: StremioAddon, type: String, query: String) {
        base("Buscar · $query", true)
        val status = loadingRow("Buscando…")
        io.execute {
            val result = runCatching {
                val acceptedTypes = when (type) { "tv" -> setOf("tv", "channel", "sports"); else -> setOf(type) }
                addon.catalogs.filter { it.type in acceptedTypes }.flatMap { catalog ->
                    runCatching { addonClient.search(addon, catalog.type, catalog.id, query) }.getOrDefault(emptyList())
                }.distinctBy { it.id }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (result.isFailure) { finishLoading(status); status.text = "No se pudo completar la búsqueda."; message(result.exceptionOrNull()?.message ?: "Error de búsqueda"); return@runOnUiThread }
                finishLoading(status)
                base("Resultados · $query", true)
                result.getOrDefault(emptyList()).forEach { meta -> addMetaRow(meta) { showAddonMeta(addon, meta) } }
                button("Volver") { loadAddonCatalog(addon, type) }
            }
        }
    }

    private fun showAddonMeta(addon: StremioAddon, meta: AddonMeta) {
        val details = buildString { if (meta.year.isNotBlank()) append("Año: ${meta.year}\n\n"); append(meta.description.ifBlank { "Sin descripción disponible." }) }
        val content = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(8), dp(4), dp(8), dp(4)) }
        if (meta.poster.isNotBlank()) content.addView(posterView(meta.poster, dp(104), dp(148)))
        content.addView(TextView(this).apply { text = details; setTextColor(Color.DKGRAY); textSize = 14f; setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        android.app.AlertDialog.Builder(this).setTitle(meta.name).setView(content)
            .setPositiveButton("Buscar fuentes") { _, _ -> loadAddonStreams(addon, meta) }
            .setNegativeButton("Cerrar", null).show()
    }

    private fun loadAddonStreams(addon: StremioAddon, meta: AddonMeta, resolveSeries: Boolean = true) {
        base("Fuentes · ${meta.name}", true)
        val status = loadingRow("Buscando enlaces de streaming…")
        io.execute {
            val result = runCatching {
                val enriched = if (resolveSeries && meta.type == "series") runCatching { addonClient.metadata(addon, meta) }.getOrNull() ?: meta else meta
                enriched
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val enriched = result.getOrDefault(meta)
                if (resolveSeries && enriched.type == "series" && enriched.videos.isNotEmpty()) {
                    val episodes = enriched.videos.sortedWith(compareBy<AddonEpisode> { it.season }.thenBy { it.episode })
                    android.app.AlertDialog.Builder(this).setTitle("Seleccionar episodio")
                        .setItems(episodes.map { it.title }.toTypedArray()) { _, which ->
                            val episode = episodes[which]
                            val episodeMeta = enriched.copy(id = episode.id, name = "${enriched.name} · ${episode.title}", videos = emptyList())
                            loadAddonStreams(addon, episodeMeta, resolveSeries = false)
                        }.setNegativeButton("Cancelar", null).show()
                    finishLoading(status)
                    status.text = "Selecciona un episodio para consultar sus fuentes."
                    return@runOnUiThread
                }
                io.execute {
                    val streamResult = runCatching { addonClient.streams(addon, enriched) }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (streamResult.isFailure) { finishLoading(status); status.text = "No se pudieron obtener fuentes."; message(streamResult.exceptionOrNull()?.message ?: "Error de fuentes"); return@runOnUiThread }
                        val streams = streamResult.getOrDefault(emptyList())
                        base("Reproducir · ${enriched.name}", true)
                        if (meta.poster.isNotBlank()) root.addView(posterView(meta.poster, dp(110), dp(154)))
                        streams.forEach { stream -> button("▶  ${stream.title.ifBlank { stream.name }}") { showPlayer(stream.url) } }
                        if (streams.isEmpty()) root.addView(TextView(this).apply { text = "No hay enlaces de reproducción disponibles. Prueba otro addon."; setTextColor(Color.LTGRAY) })
                        button("Volver a ficha") { showAddonMeta(addon, meta) }
                    }
                }
            }
        }
    }

    private fun catalogLabel(type: String): String = when (type) {
        "movie" -> "Películas"
        "tv", "channel", "sports" -> "Deportes / TV en vivo"
        else -> "Series"
    }

    private fun loadingRow(label: String): TextView {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(4), 0, dp(10)) }
        val spinner = ProgressBar(this).apply { isIndeterminate = true }
        row.addView(spinner, LinearLayout.LayoutParams(dp(22), dp(22)).apply { rightMargin = dp(10) })
        val text = TextView(this).apply { this.text = label; setTextColor(accent); textSize = 14f; tag = spinner }
        row.addView(text)
        root.addView(row)
        return text
    }

    private fun finishLoading(status: TextView?) {
        if (status == null) return
        (status.tag as? android.view.View)?.let { spinner ->
            (spinner.parent as? ViewGroup)?.removeView(spinner)
        }
        status.tag = null
    }

    private fun addMetaRow(meta: AddonMeta, action: () -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(3), 0, dp(3)); setBackgroundColor(panel); isClickable = true; isFocusable = true; setOnClickListener { action() } }
        if (meta.poster.isNotBlank()) row.addView(posterView(meta.poster, dp(64), dp(88)))
        row.addView(TextView(this).apply { text = "${meta.name}${if (meta.year.isNotBlank()) " · ${meta.year}" else ""}"; setTextColor(Color.WHITE); textSize = 15f; setPadding(dp(12), dp(8), dp(8), dp(8)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) })
    }

    private fun posterView(url: String, width: Int, height: Int): ImageView {
        val image = ImageView(this).apply { layoutParams = LinearLayout.LayoutParams(width, height); scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(Color.rgb(35, 45, 60)); contentDescription = "Póster" }
        Thread {
            val bitmap = runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 6000; connection.readTimeout = 8000
                try { connection.inputStream.use { BitmapFactory.decodeStream(it) } } finally { connection.disconnect() }
            }.getOrNull()
            if (bitmap != null) runOnUiThread { if (!isFinishing && !isDestroyed) image.setImageBitmap(bitmap) }
        }.start()
        return image
    }

    private fun showFavorites() {
        base("Mis favoritos", true)
        val saved = favorites.all()
        root.addView(TextView(this).apply {
            text = "${saved.size} canales guardados"
            setTextColor(accent); textSize = 15f; setPadding(0, 0, 0, dp(12))
        })
        if (saved.isEmpty()) {
            root.addView(TextView(this).apply {
                text = "Todavía no tienes canales favoritos.\nAbre un proveedor y pulsa ☆ junto al canal que quieras guardar."
                setTextColor(Color.LTGRAY); textSize = 16f; setPadding(0, dp(12), 0, dp(12))
            })
        } else {
            saved.forEach { favorite ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val play = Button(this).apply {
                    text = "▶  ${favorite.name}\n${favorite.providerName}${if (favorite.category.isNotBlank()) " · ${favorite.category}" else ""}"
                    isAllCaps = false; setTextColor(Color.WHITE); setBackgroundColor(panel)
                    setOnClickListener { showPlayer(favorite.url) }
                }
                row.addView(play, LinearLayout.LayoutParams(0, dp(64), 1f).apply { rightMargin = dp(6) })
                val remove = Button(this).apply {
                    text = "★"; isAllCaps = false; setTextColor(accent); setBackgroundColor(panel)
                    contentDescription = "Quitar ${favorite.name} de favoritos"
                    setOnClickListener { favorites.remove(favorite.providerId, favorite.url); showFavorites() }
                }
                row.addView(remove, LinearLayout.LayoutParams(dp(58), dp(58)))
                root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(68)).apply { bottomMargin = dp(5) })
            }
        }
        button("Volver al inicio") { showHome() }
    }

    private fun loadEpg(provider: Provider, channels: List<StreamSource>, forceRefresh: Boolean = false) {
        val epgUrl = EpgRefreshWorker.epgUrl(provider)
        if (epgUrl == null) {
            message("Este proveedor M3U no tiene una URL XMLTV configurada. Edita el proveedor para añadirla.")
            return
        }
        base("Guía de programación · EPG")
        val status = loadingRow("Buscando guía guardada…")
        button("Volver a canales") { loadChannels(provider) }
        io.execute {
            val cached = epgCache.read(epgUrl)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (cached != null && !forceRefresh) {
                    val ageMinutes = ((System.currentTimeMillis() - cached.savedAt).coerceAtLeast(0) / 60000L)
                    showEpgGrid(provider, channels, cached.programs, "Guía guardada · hace ${ageMinutes} min")
                    if (!epgCache.isFresh(cached)) refreshEpgInBackground(provider, channels, epgUrl, statusMessage = "Actualizando guía en segundo plano…")
                } else {
                    status.text = if (forceRefresh) "Actualizando guía XMLTV…" else "Descargando guía XMLTV…"
                    refreshEpgInBackground(provider, channels, epgUrl, status)
                }
            }
        }
    }

    private fun refreshEpgInBackground(
        provider: Provider,
        channels: List<StreamSource>,
        epgUrl: String,
        status: TextView? = null,
        statusMessage: String? = null
    ) {
        if (statusMessage != null) status?.text = statusMessage
        io.execute {
            val result = runCatching { epgApi.load(epgUrl).also { epgCache.write(epgUrl, it) } }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (result.isSuccess) {
                    showEpgGrid(provider, channels, result.getOrDefault(emptyList()), "Guía actualizada · ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}")
                } else if (epgCache.read(epgUrl) == null) {
                    finishLoading(status)
                    status?.text = "No se pudo cargar la guía."
                    message(result.exceptionOrNull()?.message ?: "Error al leer XMLTV")
                    button("Volver a canales") { loadChannels(provider) }
                } else {
                    message("No se pudo actualizar la guía. Se conserva la copia guardada.")
                }
            }
        }
    }

    /** Guía tipo televisión: columna fija de canales y una línea de tiempo desplazable. */
    private fun showEpgGrid(provider: Provider, channels: List<StreamSource>, programs: List<EpgProgram>, cacheLabel: String = "Guía disponible") {
        base("Guía de TV · ${provider.name}", true)
        val now = System.currentTimeMillis()
        val hourMs = 60L * 60L * 1000L
        val windowStart = (now / hourMs) * hourMs
        val windowHours = 6
        val windowEnd = windowStart + windowHours * hourMs
        val pixelsPerHour = 180
        val channelWidth = 132
        val timelineWidth = windowHours * pixelsPerHour
        val formatter = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        val matched = channels.mapNotNull { channel ->
            val ids = listOfNotNull(channel.tvgId?.takeIf { it.isNotBlank() }, channel.name)
                .map { normalizeEpgKey(it) }.toSet()
            val items = programs.filter { normalizeEpgKey(it.channelId) in ids && it.stopUtcMillis > windowStart && it.startUtcMillis < windowEnd }
                .sortedBy { it.startUtcMillis }
            if (items.isEmpty()) null else channel to items
        }

        root.addView(TextView(this).apply {
            text = "${matched.size} canales con programación · ${programs.size} programas XMLTV · hora local\n$cacheLabel"
            setTextColor(accent); textSize = 13f; setPadding(0, 0, 0, 10)
        })
        val hint = TextView(this).apply {
            text = "Desliza horizontalmente para consultar horarios. Selecciona un programa para ver sus detalles."
            setTextColor(Color.LTGRAY); textSize = 12f; setPadding(0, 0, 0, 10)
        }
        root.addView(hint)

        // Cabecera de horas, alineada con el área de programación de cada canal.
        val synchronizedScrolls = mutableListOf<HorizontalScrollView>()
        var syncingScroll = false
        fun registerSynchronizedScroll(view: HorizontalScrollView) {
            synchronizedScrolls += view
            view.setOnScrollChangeListener { _, scrollX, _, _, _ ->
                if (!syncingScroll) {
                    syncingScroll = true
                    synchronizedScrolls.filter { it !== view }.forEach { it.scrollTo(scrollX, 0) }
                    syncingScroll = false
                }
            }
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(panel) }
        header.addView(TextView(this).apply { text = "CANALES"; setTextColor(accent); textSize = 12f; gravity = Gravity.CENTER; setPadding(4, 8, 4, 8) }, LinearLayout.LayoutParams(dp(channelWidth), dp(42)))
        val timeScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = true; isFillViewport = false }
        val timeStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(panel) }
        repeat(windowHours) { index ->
            val hour = windowStart + index * hourMs
            timeStrip.addView(TextView(this).apply {
                text = formatter.format(java.util.Date(hour)); setTextColor(Color.WHITE); textSize = 13f
                gravity = Gravity.CENTER_VERTICAL or Gravity.START; setPadding(10, 0, 0, 0)
                setBackgroundColor(Color.rgb(27, 41, 61))
            }, LinearLayout.LayoutParams(dp(pixelsPerHour), dp(42)).apply { setMargins(1, 0, 1, 0) })
        }
        timeScroll.addView(timeStrip, android.widget.FrameLayout.LayoutParams(dp(timelineWidth), dp(42)))
        registerSynchronizedScroll(timeScroll)
        header.addView(timeScroll, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(header)

        if (matched.isEmpty()) {
            root.addView(TextView(this).apply {
                text = "La guía se descargó, pero no encontramos coincidencias para estos canales. Verifica que los tvg-id de la lista M3U coincidan con los identificadores channel del XMLTV."
                setTextColor(Color.LTGRAY); textSize = 15f; setPadding(12, 20, 12, 20)
            })
        } else {
            matched.forEachIndexed { rowIndex, pair ->
                val (channel, items) = pair
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(if (rowIndex % 2 == 0) panel else Color.rgb(14, 22, 36)) }
                val channelButton = TextView(this).apply {
                    text = channel.name; setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER
                    setPadding(6, 4, 6, 4); isFocusable = true; isClickable = true
                    setOnClickListener { showPlayer(channel.url) }
                    contentDescription = "Reproducir canal ${channel.name}"
                }
                row.addView(channelButton, LinearLayout.LayoutParams(dp(channelWidth), dp(78)).apply { setMargins(0, 1, 0, 1) })

                val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 1, 0, 1) }
                var cursor = windowStart
                items.forEach { program ->
                    val clippedStart = maxOf(program.startUtcMillis, windowStart, cursor)
                    val clippedEnd = minOf(program.stopUtcMillis, windowEnd)
                    if (clippedEnd <= clippedStart) return@forEach
                    val gapWidth = (((clippedStart - cursor).coerceAtLeast(0) * pixelsPerHour) / hourMs).toInt()
                    if (gapWidth > 0) strip.addView(TextView(this).apply { setBackgroundColor(Color.rgb(10, 16, 27)) }, LinearLayout.LayoutParams(dp(gapWidth), dp(76)))
                    val durationWidth = (((clippedEnd - clippedStart) * pixelsPerHour) / hourMs).toInt().coerceAtLeast(76)
                    val isCurrent = program.startUtcMillis <= now && program.stopUtcMillis > now
                    val cell = Button(this).apply {
                        text = "${if (isCurrent) "● " else ""}${formatter.format(java.util.Date(program.startUtcMillis))}  ${program.title}"
                        textSize = 11f; isAllCaps = false; gravity = Gravity.CENTER_VERTICAL or Gravity.START
                        setPadding(8, 4, 8, 4); setTextColor(Color.WHITE)
                        setBackgroundColor(if (isCurrent) Color.rgb(16, 105, 103) else Color.rgb(35, 51, 73))
                        isFocusable = true
                        setOnClickListener { showProgramDetails(channel, program) }
                    }
                    strip.addView(cell, LinearLayout.LayoutParams(dp(durationWidth), dp(76)).apply { setMargins(1, 0, 1, 0) })
                    cursor = clippedEnd
                }
                val tailWidth = (((windowEnd - cursor).coerceAtLeast(0) * pixelsPerHour) / hourMs).toInt()
                if (tailWidth > 0) strip.addView(TextView(this).apply { setBackgroundColor(Color.rgb(10, 16, 27)) }, LinearLayout.LayoutParams(dp(tailWidth), dp(76)))
                val rowScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = true; isFillViewport = false; addView(strip) }
                registerSynchronizedScroll(rowScroll)
                row.addView(rowScroll, LinearLayout.LayoutParams(0, dp(78), 1f))
                root.addView(row)
            }
        }
        button("Actualizar guía ahora") { loadEpg(provider, channels, forceRefresh = true) }
        button("Volver a canales") { loadChannels(provider) }
        button("Inicio") { showHome() }
    }

    private fun showProgramDetails(channel: StreamSource, program: EpgProgram) {
        val time = java.text.SimpleDateFormat("EEE d MMM · HH:mm", java.util.Locale.getDefault())
        val details = "${channel.name}\n${time.format(java.util.Date(program.startUtcMillis))} – ${time.format(java.util.Date(program.stopUtcMillis))}\n\n${program.description.ifBlank { "Sin descripción disponible." }}"
        android.app.AlertDialog.Builder(this)
            .setTitle(program.title)
            .setMessage(details)
            .setPositiveButton("Ver canal") { _, _ -> showPlayer(channel.url) }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun normalizeEpgKey(value: String): String = value.trim().lowercase(java.util.Locale.ROOT)
        .replace(Regex("\\s+"), " ")

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showPlayer(streamUrl: String?) {
        base("Reproductor Zico")
        val playerView = PlayerView(this).apply { useController = true; setBackgroundColor(Color.BLACK) }
        val playerHeight = (resources.displayMetrics.widthPixels * 9f / 16f).toInt().coerceAtLeast(dp(180))
        root.addView(playerView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, playerHeight))
        val url = field("Pega una URL HLS / MP4 autorizada")
        val status = TextView(this).apply { setTextColor(accent); textSize = 14f }
        root.addView(status)
        button("Reproducir") {
            val target = streamUrl ?: url.text.toString().trim()
            if (target.isBlank() || !(target.startsWith("https://") || target.startsWith("http://"))) { message("Introduce una URL HTTP(S) válida."); return@button }
            player?.release()
            player = ExoPlayer.Builder(this).build().also { exo ->
                playerView.player = exo
                exo.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) { status.text = "Error de reproducción: ${error.errorCodeName}" }
                    override fun onPlaybackStateChanged(playbackState: Int) { status.text = when (playbackState) { Player.STATE_BUFFERING -> "Cargando…"; Player.STATE_READY -> "Reproduciendo"; Player.STATE_ENDED -> "Finalizado"; else -> status.text } }
                })
                exo.setMediaItem(MediaItem.fromUri(target)); exo.prepare(); exo.playWhenReady = true
            }
        }
        if (streamUrl != null) button("Volver a canales") { playerView.player = null; player?.release(); player = null; repository.lastUsed()?.let { loadChannels(it) } ?: showHome() }
        button("Volver al inicio") { playerView.player = null; player?.release(); player = null; showHome() }
    }

    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentScreenTitle == "ZICO IPTV") super.onBackPressed() else showHome()
    }

    override fun onStop() { super.onStop(); player?.pause() }
    override fun onDestroy() { player?.release(); player = null; io.shutdownNow(); super.onDestroy() }
}
