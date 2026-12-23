package com.remote.lg.data

import com.remote.lg.tv.TvPlatform
import com.remote.lg.tv.discovery.TvDiscovery

/** Televisor guardado con el nombre que eligió la persona. */
data class TvProfile(
    val id: String,
    val label: String,
    val ip: String,
    val platform: TvPlatform,
    val clientKey: String? = null,
    val wolMac: String = "",
    /** Nombre que anuncia la TV en la red; sirve para reconocerla si cambia de IP. */
    val deviceName: String? = null,
)

/**
 * True si el televisor encontrado en la red es este perfil: misma IP, o el
 * mismo nombre de dispositivo (el router puede haberle dado otra IP).
 */
fun TvProfile.matches(found: TvDiscovery.FoundTv): Boolean =
    platform == found.platform &&
        (ip == found.ip || (!deviceName.isNullOrBlank() && deviceName == found.name))
