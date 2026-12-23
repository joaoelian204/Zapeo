package com.remote.lg.ui.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remote.lg.tv.LogoType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Descarga y cachea los logos reales de las apps.
 *
 * Estrategia:
 *  1. Caché en memoria (LruCache) y en disco (`cacheDir/applogos`).
 *  2. Búsqueda en la iTunes Search API por nombre de app -> artwork 512×512.
 *  3. Respaldo con el favicon de Google para marcas conocidas.
 *  4. Si no hay red, la UI dibuja el logo estilizado de siempre.
 *
 * La URL resuelta se guarda en SharedPreferences para no repetir la búsqueda.
 */
object AppLogoRepository {

    private const val PREFS = "app_logos"
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val memory = object : LruCache<String, Bitmap>(32) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    private val locks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()

    private val searchTerms = mapOf(
        "netflix" to "netflix",
        "youtube" to "youtube",
        "prime video" to "prime video",
        "amazon prime video" to "prime video",
        "disney+" to "disney+",
        "disney plus" to "disney+",
        "max" to "hbo max",
        "hbo max" to "hbo max",
        "spotify" to "spotify",
        "twitch" to "twitch",
        "plex" to "plex",
        "apple tv" to "apple tv",
        "paramount+" to "paramount+",
        "crunchyroll" to "crunchyroll",
        "pluto tv" to "pluto tv"
    )

    private val domains = mapOf(
        "netflix" to "netflix.com",
        "youtube" to "youtube.com",
        "prime video" to "primevideo.com",
        "amazon prime video" to "primevideo.com",
        "disney+" to "disneyplus.com",
        "disney plus" to "disneyplus.com",
        "max" to "max.com",
        "hbo max" to "max.com",
        "spotify" to "spotify.com",
        "twitch" to "twitch.tv",
        "plex" to "plex.tv",
        "apple tv" to "apple.com",
        "paramount+" to "paramountplus.com",
        "crunchyroll" to "crunchyroll.com",
        "pluto tv" to "pluto.tv"
    )

    /** Devuelve el bitmap ya cargado, sin bloquear. */
    fun peek(name: String): Bitmap? = memory.get(cacheKey(name))

    suspend fun load(context: Context, name: String): Bitmap? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return null
        val key = cacheKey(cleanName)

        memory.get(key)?.let { return it }

        val lock = locks.getOrPut(key) { Mutex() }
        return withContext(Dispatchers.IO) {
            lock.withLock {
                memory.get(key)?.let { return@withLock it }

                val dir = File(context.cacheDir, "applogos").apply { mkdirs() }
                val file = File(dir, "$key.img")
                if (file.exists()) {
                    decode(file.readBytes())?.let {
                        memory.put(key, it)
                        return@withLock it
                    }
                }

                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val cachedUrl = prefs.getString(key, null)
                val urls = LinkedHashSet<String>()
                if (!cachedUrl.isNullOrBlank()) urls.add(cachedUrl)
                resolveUrl(cleanName)?.let { urls.add(it) }
                faviconUrl(cleanName)?.let { urls.add(it) }

                for (url in urls) {
                    val bytes = download(url) ?: continue
                    val bitmap = decode(bytes) ?: continue
                    runCatching { file.writeBytes(bytes) }
                    prefs.edit().putString(key, url).apply()
                    memory.put(key, bitmap)
                    prune(dir)
                    return@withLock bitmap
                }
                null
            }
        }
    }

    private fun cacheKey(name: String): String {
        val slug = name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "app" }
        return "${slug}_${Integer.toHexString(name.hashCode())}"
    }

    /** Busca el artwork 512×512 en la iTunes Search API. */
    private fun resolveUrl(name: String): String? {
        val term = searchTerms[name.lowercase()] ?: name
        val encoded = URLEncoder.encode(term, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&entity=software&limit=1&country=us"
        val body = download(url)?.toString(Charsets.UTF_8) ?: return null
        return runCatching {
            val results = JSONObject(body).optJSONArray("results") ?: return@runCatching null
            if (results.length() == 0) return@runCatching null
            val item = results.getJSONObject(0)
            val artwork = item.optString("artworkUrl512").takeIf { it.isNotBlank() }
                ?: item.optString("artworkUrl100").takeIf { it.isNotBlank() }
                ?: return@runCatching null
            artwork
                .replace("/100x100bb", "/512x512bb")
                .replace("100x100bb", "512x512bb")
        }.getOrNull()
    }

    private fun faviconUrl(name: String): String? {
        val domain = domains[name.lowercase()] ?: return null
        return "https://www.google.com/s2/favicons?sz=256&domain=$domain"
    }

    private fun download(url: String): ByteArray? = runCatching {
        if (!url.startsWith("http")) return@runCatching null
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            response.body?.bytes()
        }
    }.getOrNull()

    private fun decode(bytes: ByteArray): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) {
            sample *= 2
        }
        BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }.getOrNull()

    /** Evita que la caché de disco crezca sin límite. */
    private fun prune(dir: File) {
        runCatching {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
            if (files.size > 120) files.drop(100).forEach { it.delete() }
        }
    }
}

/** Logo de una app: imagen real descargada, con respaldo dibujado localmente. */
@Composable
fun AppLogo(
    type: LogoType,
    name: String = "",
    size: Dp = 54.dp
) {
    val context = LocalContext.current
    // En vistas previas y capturas no se descarga nada: se dibuja el logo local.
    val preview = LocalInspectionMode.current
    val label = name.ifBlank { type.name.lowercase().replaceFirstChar { it.uppercase() } }
    val bitmap by produceState<Bitmap?>(initialValue = AppLogoRepository.peek(label), label) {
        if (value == null && !preview) {
            value = AppLogoRepository.load(context, label)
        }
    }

    val radius = RoundedCornerShape(size * 0.22f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(radius)
            .background(brandBg(type)),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            FallbackLogo(type = type, name = name, size = size)
        }
    }
}

@Composable
private fun FallbackLogo(type: LogoType, name: String, size: Dp) {
    when (type) {
        LogoType.NETFLIX -> Text(
            "N", color = Color(0xFFE50914),
            fontSize = (size.value * 0.62f).sp, fontWeight = FontWeight.Black
        )
        LogoType.YOUTUBE -> Canvas(Modifier.size(size * 0.46f)) {
            val p = Path().apply {
                moveTo(this@Canvas.size.width * 0.18f, this@Canvas.size.height * 0.12f)
                lineTo(this@Canvas.size.width * 0.18f, this@Canvas.size.height * 0.88f)
                lineTo(this@Canvas.size.width * 0.90f, this@Canvas.size.height * 0.5f)
                close()
            }
            drawPath(p, Color.White)
        }
        LogoType.PRIME -> Text(
            "prime\nvideo", color = Color.White,
            fontSize = (size.value * 0.19f).sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, lineHeight = (size.value * 0.20f).sp
        )
        LogoType.DISNEY -> Text(
            "Disney+", color = Color.White,
            fontSize = (size.value * 0.20f).sp, fontWeight = FontWeight.Bold
        )
        LogoType.MAX -> Text(
            "max", color = Color.White,
            fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Black
        )
        LogoType.SPOTIFY -> Canvas(Modifier.size(size * 0.62f)) {
            val w = this.size.width; val h = this.size.height
            drawCircle(Color(0xFF1DB954), radius = w * 0.5f, center = Offset(w / 2, h / 2))
            // tres ondas negras sobre el círculo verde
            drawArc(
                Color.Black, startAngle = 200f, sweepAngle = 140f, useCenter = false,
                topLeft = Offset(w * 0.18f, h * 0.22f), size = Size(w * 0.64f, h * 0.56f),
                style = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
            )
            drawArc(
                Color.Black, startAngle = 200f, sweepAngle = 140f, useCenter = false,
                topLeft = Offset(w * 0.24f, h * 0.36f), size = Size(w * 0.52f, h * 0.44f),
                style = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
            )
            drawArc(
                Color.Black, startAngle = 200f, sweepAngle = 140f, useCenter = false,
                topLeft = Offset(w * 0.30f, h * 0.50f), size = Size(w * 0.40f, h * 0.32f),
                style = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
            )
        }
        LogoType.TWITCH -> Text(
            "twitch", color = Color.White,
            fontSize = (size.value * 0.20f).sp, fontWeight = FontWeight.Bold
        )
        LogoType.PLEX -> Text(
            "PLEX", color = Color(0xFFE5A00D),
            fontSize = (size.value * 0.24f).sp, fontWeight = FontWeight.Black
        )
        LogoType.GENERIC -> Text(
            name.take(1).uppercase().ifEmpty { "?" }, color = Color.White,
            fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold
        )
    }
}

private fun brandBg(type: LogoType): Color = when (type) {
    LogoType.NETFLIX -> Color(0xFF0B0B0B)
    LogoType.YOUTUBE -> Color(0xFFFF0000)
    LogoType.PRIME -> Color(0xFF0F79AF)
    LogoType.DISNEY -> Color(0xFF0C1A3A)
    LogoType.MAX -> Color(0xFF12002B)
    LogoType.SPOTIFY -> Color(0xFF0B0B0B)
    LogoType.TWITCH -> Color(0xFF9146FF)
    LogoType.PLEX -> Color(0xFF1A1A1A)
    LogoType.GENERIC -> Color(0xFF2A2A32)
}
