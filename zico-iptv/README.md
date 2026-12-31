# Zico IPTV 1.0.0

Proyecto Android para instalación privada mediante APK. Interfaz oscura, reproducción con Media3/ExoPlayer y soporte de listas M3U/M3U8, Xtream Codes y addons compatibles con Stremio. Utiliza únicamente listas, addons y fuentes de contenido que tengas autorización para usar.

## Cambios de 1.0.0

- User-Agent unificado en clientes de proveedores, EPG y addons.
- Sección **Deportes / TV en vivo**, compatible con catálogos Stremio declarados como `tv`, `channel` o `sports`.
- Consulta de metadatos de series y selector de temporada/episodio cuando el addon devuelve `videos`.
- Pósteres en catálogos, resultados de búsqueda, ficha y pantalla de fuentes.
- Indicadores de carga en catálogos, búsquedas, fuentes y EPG.
- Un fallo de búsqueda en un catálogo individual ya no impide consultar los demás.
- Conversión de addons a JSON centralizada en `AddonRepository`.
- Player dimensionado inicialmente a 16:9.
- En la carga de canales, el botón de salida se llama **Volver al inicio**; no cancela la petición en curso.

## Requisitos

- Android 6.0 o superior (API 23+).
- Android Studio y Android SDK para compilar el APK.
- Se conservan `minSdk = 23`, `targetSdk = 28`, `allowBackup = false` y `usesCleartextTraffic = true`, tal como estaban definidos en el proyecto base.
- No se añadieron permisos ni dependencias de librerías.

## Instalar proveedores M3U / Xtream

1. Abre **TV en vivo · Administrar proveedores**.
2. Pulsa **Agregar proveedor** y escribe un nombre.
3. Para M3U/M3U8, selecciona ese tipo y pega la URL de la lista.
4. Para Xtream Codes, selecciona Xtream e introduce servidor, usuario y contraseña.
5. Opcionalmente, añade la URL XMLTV para la guía EPG.
6. Guarda. Las credenciales de proveedor se almacenan mediante el mecanismo cifrado existente del proyecto.

## Instalar addons

1. Abre **Administrar addons** → **Instalar addon por URL**.
2. Pega la URL completa del `manifest.json` y pulsa **Verificar e instalar**.
3. El addon aparecerá en los catálogos que declare. Los addons pueden declarar `movie`, `series`, `tv` o `channel`; la sección deportiva también reconoce `sports`.
4. Para películas y series, abre el catálogo, selecciona un título y consulta sus fuentes. Para series, si el addon ofrece metadatos `meta` con episodios, selecciona el episodio antes de buscar enlaces.

### StremVerse

Manifest público indicado por la página del addon: `https://stremverse1.alwaysdata.net/manifest.json`. Puedes pegarlo en **Administrar addons** → **Instalar addon por URL**. StremVerse ofrece eventos deportivos, repeticiones y destacados; la disponibilidad y compatibilidad de cada fuente dependen del propio addon y de sus proveedores externos. Consulta también su [sitio oficial](https://stremverse1.alwaysdata.net/).

## Notas técnicas y limitaciones

- El cliente Stremio implementa el subconjunto HTTP de `manifest`, `catalog`, `meta` y `stream`. Algunos addons pueden requerir autenticación, parámetros adicionales, subtítulos, proxy, DRM u otros recursos no implementados.
- Los IDs de episodios se toman de `meta.videos[].id` cuando el addon los proporciona; no se asume un formato único de ID.
- La descarga de pósteres se realiza en segundo plano con `HttpURLConnection`, sin añadir una biblioteca de imágenes.
- No se descargan películas ni episodios al almacenamiento local.
- No se incluyen anuncios, analítica ni rastreadores.

## Estado de compilación

Este archivo ZIP contiene el código fuente. La integridad del ZIP se verificó, pero no se afirma una compilación APK ni una prueba en dispositivo hasta ejecutar esas validaciones en un entorno Android/Gradle.


## Versión 1.0.2

- Formulario de proveedor reorganizado: el tipo de conexión se selecciona primero.
- M3U/M3U8 muestra nombre, URL de lista y EPG opcional.
- Xtream Codes muestra nombre, servidor, usuario, contraseña y EPG opcional.
- Campos con etiquetas, fondo oscuro y texto blanco explícito para mejorar la legibilidad.
- El botón Atrás de Android vuelve a la pantalla principal desde las secciones internas.


## Versión 1.0.4

- La pantalla principal ahora permite desplazamiento vertical para acceder a todos los botones sin reducir su tamaño.
- Se conserva el diseño visual, el logotipo y las funciones existentes.

## Versión 1.0.3
- Identidad visual Zico IPTV con icono de aplicación propio y marca en las pantallas.
- Interfaz oscura renovada con botones de alto contraste, bordes y tipografía más legible.
- Pantalla principal con logo y mensaje de bienvenida.
- Campo de contraseña con control para mostrar u ocultar el texto.
- Se conservan los módulos existentes de proveedores, reproducción, EPG, favoritos y addons.
