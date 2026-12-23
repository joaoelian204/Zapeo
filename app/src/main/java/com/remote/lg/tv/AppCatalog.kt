package com.remote.lg.tv

/** Apps conocidas con su logo reconocible. */
enum class LogoType { NETFLIX, YOUTUBE, PRIME, DISNEY, MAX, SPOTIFY, TWITCH, PLEX, GENERIC }

data class CatalogApp(
    val id: String,
    val name: String,
    val logo: LogoType
)

/**
 * Una app popular con su identificador en cada sistema:
 *  - [webosId]: id de la app en LG webOS.
 *  - [androidPackage]: paquete en Android TV / Google TV (lo que la TV
 *    informa como app en primer plano).
 *  - [androidLink]: enlace que Android TV abre directamente en la app. Si es
 *    null se usa `market://launch?id=<paquete>`, que abre la app instalada.
 */
data class KnownApp(
    val name: String,
    val logo: LogoType,
    val webosId: String,
    val androidPackage: String,
    val androidLink: String? = null,
)

/**
 * Catálogo de apps populares que la gente instala en la TV (no apps de sistema).
 * En LG se muestran solo las que estén realmente instaladas; Android TV no
 * permite listar apps por red, así que se muestra el catálogo completo.
 */
object AppCatalog {
    val KNOWN: List<KnownApp> = listOf(
        KnownApp("Netflix", LogoType.NETFLIX, "netflix", "com.netflix.ninja", "https://www.netflix.com/title"),
        KnownApp("YouTube", LogoType.YOUTUBE, "youtube.leanback.v4", "com.google.android.youtube.tv", "https://www.youtube.com"),
        KnownApp("Prime Video", LogoType.PRIME, "amazon", "com.amazon.amazonvideo.livingroom", "https://app.primevideo.com"),
        KnownApp("Disney+", LogoType.DISNEY, "com.disney.disneyplus", "com.disney.disneyplus", "https://www.disneyplus.com"),
        KnownApp("Max", LogoType.MAX, "com.wbd.stream", "com.wbd.stream", "https://play.max.com"),
        KnownApp("Spotify", LogoType.SPOTIFY, "spotify-beehive", "com.spotify.tv.android", "spotify://"),
        KnownApp("Twitch", LogoType.TWITCH, "com.twitch.tv", "tv.twitch.android.app", "twitch://home"),
        KnownApp("Plex", LogoType.PLEX, "cdp-plex", "com.plexapp.android", "plex://"),
        KnownApp("Apple TV", LogoType.GENERIC, "com.apple.appletv", "com.apple.atve.androidtv.appletv", "https://tv.apple.com"),
        KnownApp("Paramount+", LogoType.GENERIC, "com.cbs.ott", "com.cbs.ott"),
        KnownApp("Crunchyroll", LogoType.GENERIC, "com.crunchyroll.crunchyroll", "com.crunchyroll.crunchyroid"),
        KnownApp("Pluto TV", LogoType.GENERIC, "com.pluto.tv", "tv.pluto.android"),
        KnownApp("YouTube Music", LogoType.YOUTUBE, "youtube.music", "com.google.android.youtube.tvmusic"),
        KnownApp("ViX", LogoType.GENERIC, "vix", "com.univision.prendetv"),
    )

    /** Catálogo con los ids de LG webOS (se cruza con lo instalado en la TV). */
    val ALL: List<CatalogApp> = KNOWN.map { CatalogApp(it.webosId, it.name, it.logo) }

    /** Catálogo con los paquetes de Android TV / Google TV. */
    val ANDROID: List<CatalogApp> = KNOWN.map { CatalogApp(it.androidPackage, it.name, it.logo) }

    /** App conocida que corresponde a un id de cualquiera de los dos sistemas. */
    fun find(appId: String): KnownApp? {
        val id = appId.lowercase()
        KNOWN.firstOrNull { id == it.androidPackage.lowercase() || id == it.webosId.lowercase() }
            ?.let { return it }
        return KNOWN.firstOrNull {
            val known = it.webosId.lowercase()
            known.length >= 3 && id.contains(known)
        }
    }

    /** Devuelve el logo para un appId arbitrario (para apps no catalogadas). */
    fun logoFor(appId: String): LogoType = find(appId)?.logo ?: LogoType.GENERIC
}
