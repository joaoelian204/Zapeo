package com.remote.lg.tv.discovery

import com.remote.lg.tv.AppInfo
import com.remote.lg.tv.TvClient
import com.remote.lg.tv.TvPlatform
import com.remote.lg.tv.lg.SsapClient
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap


/**
 * Descubre televisores LG (webOS/SSAP) y Android TV / Google TV (Remote v2).
 *
 * Usa tres vías complementarias:
 *  1) SSDP/UPnP (M-SEARCH), como se anuncian las TVs LG.
 *  2) mDNS, donde Android TV publica `_androidtvremote2._tcp`.
 *  3) Escaneo del subnet activo por los puertos 3000 (LG) y 6466/6467 (Android TV).
 *
 * La TV se identifica por sus puertos abiertos: 3000 -> LG, 6466/6467 -> Android TV.
 */
object TvDiscovery {

    private const val TAG = "TvDiscovery"
    private const val SSAP_PORT = 3000
    private const val ATV_REMOTE_PORT = 6466
    private const val ATV_PAIRING_PORT = 6467
    private const val CONNECT_TIMEOUT_MS = 500
    /** Las TV en Wi-Fi con ahorro de energía pueden tardar más de medio segundo. */
    private const val CONFIRM_TIMEOUT_MS = 1500
    private const val NSD_WINDOW_MS = 3500L
    private const val ATV_SERVICE = "_androidtvremote2._tcp."
    private const val CAST_SERVICE = "_googlecast._tcp."

    data class FoundTv(
        val ip: String,
        val name: String,
        val platform: TvPlatform
    )

    /** Detecta el tipo de TV de una IP concreta mirando sus puertos abiertos. */
    suspend fun detectPlatform(ip: String): TvPlatform = withContext(Dispatchers.IO) {
        when {
            isPortOpen(ip, ATV_REMOTE_PORT, CONFIRM_TIMEOUT_MS) ||
                isPortOpen(ip, ATV_PAIRING_PORT, CONFIRM_TIMEOUT_MS) -> TvPlatform.ANDROID_TV
            isPortOpen(ip, SSAP_PORT, CONFIRM_TIMEOUT_MS) -> TvPlatform.LG
            else -> TvPlatform.UNKNOWN
        }
    }

    suspend fun discover(
        context: Context,
        /** Clave guardada de la TV LG en esa IP; sin clave no se prueba (evita avisos en TVs ajenas). */
        keyFor: (String) -> String?,
        onProgress: (String) -> Unit = {}
    ): List<FoundTv> = coroutineScope {
        val app = context.applicationContext

        onProgress("Buscando televisores en tu red…")

        // --- SSDP/UPnP (LG), mDNS crudo y NsdManager (Android TV) en paralelo ---
        val ssdpDeferred = async(Dispatchers.IO) { ssdpDiscover(app) }
        val mdnsDeferred = async(Dispatchers.IO) { mdnsDiscover(app) }
        val nsdDeferred = async(Dispatchers.IO) { nsdDiscover(app) }
        val ssdp = ssdpDeferred.await()
        val mdns = mdnsDeferred.await()
        val nsd = nsdDeferred.await()
        Log.d(TAG, "SSDP encontró: ${ssdp.keys}")
        Log.d(TAG, "mDNS encontró: $mdns")
        Log.d(TAG, "NSD encontró: $nsd")

        // --- Escaneo de las subredes Wi-Fi como respaldo ---
        val prefixes = withContext(Dispatchers.IO) { lanPrefixes(app) }
        val scanned = if (prefixes.isNotEmpty()) {
            onProgress("Revisando la red ${prefixes.joinToString { "$it.0/24" }}…")
            val ips = prefixes.flatMap { p -> (1..254).map { "$p.$it" } }
            scanHosts(ips, onFound = {})
        } else {
            onProgress("No pude leer tu red; uso solo SSDP y mDNS.")
            emptyMap()
        }
        Log.d(TAG, "Escaneo de puertos: $scanned")

        val candidates = (ssdp.keys + mdns.keys + nsd.keys + scanned.keys).toSet()
        if (candidates.isEmpty()) {
            onProgress("No encontré televisores. Verifica que estén encendidos y en la misma red.")
            return@coroutineScope emptyList()
        }

        onProgress("Confirmando ${candidates.size} dispositivo(s)…")

        val results = candidates.map { ip ->
            async(Dispatchers.IO) {
                val ports = scanned[ip].orEmpty()
                val advertised = nsd[ip]
                // Un servicio _androidtvremote2 anunciado ya prueba que es Android TV,
                // aunque la TV tarde en aceptar la conexión de prueba.
                val atv = advertised?.remote == true ||
                    ATV_REMOTE_PORT in ports || ATV_PAIRING_PORT in ports ||
                    isPortOpen(ip, ATV_REMOTE_PORT, CONFIRM_TIMEOUT_MS) ||
                    isPortOpen(ip, ATV_PAIRING_PORT, CONFIRM_TIMEOUT_MS)
                // Android TV va primero: algunas (TCL, Hisense, Sony) también
                // abren el 3000 y antes se confundían con una LG.
                val lg = !atv && (SSAP_PORT in ports || isPortOpen(ip, SSAP_PORT, CONFIRM_TIMEOUT_MS))

                val name = advertised?.name?.takeIf { it.isNotBlank() }
                    ?: mdns[ip]?.takeIf { it.isNotBlank() }
                    ?: ssdp[ip]?.takeIf { it.isNotBlank() }

                when {
                    atv -> FoundTv(ip, name ?: "Android TV", TvPlatform.ANDROID_TV)
                    lg -> FoundTv(ip, probeLgName(ip, keyFor(ip)) ?: name ?: "Televisor LG", TvPlatform.LG)
                    else -> null
                }
            }
        }.awaitAll().filterNotNull()
            .distinctBy { it.ip }
            .sortedWith(compareBy({ it.platform.ordinal }, { it.name.lowercase() }))

        onProgress(
            when {
                results.isEmpty() -> "No encontré televisores compatibles."
                results.size == 1 -> "Encontré ${results[0].name}. Toca para conectar."
                else -> "Encontré ${results.size} televisores. Elige uno."
            }
        )
        results
    }

    // ------------------------------------------------------------------
    //  SSDP / UPnP
    // ------------------------------------------------------------------
    private fun ssdpDiscover(context: Context): Map<String, String> {
        val found = ConcurrentHashMap<String, String>()
        var lock: WifiManager.MulticastLock? = null
        var socket: DatagramSocket? = null
        return try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            lock = wifi.createMulticastLock("ssdpDiscovery").apply {
                setReferenceCounted(false)
                acquire()
            }

            socket = DatagramSocket().apply { soTimeout = 900 }
            val group = InetAddress.getByName("239.255.255.250")
            val searches = listOf(
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                "urn:dial-multiscreen-org:service:dial:1",
                "upnp:rootdevice"
            )

            repeat(2) {
                searches.forEach { st ->
                    val search = (
                        "M-SEARCH * HTTP/1.1\r\n" +
                        "HOST: 239.255.255.250:1900\r\n" +
                        "MAN: \"ssdp:discover\"\r\n" +
                        "MX: 2\r\n" +
                        "ST: $st\r\n\r\n"
                    ).toByteArray(Charsets.UTF_8)
                    runCatching {
                        socket.send(DatagramPacket(search, search.size, group, 1900))
                    }
                }
                Thread.sleep(120)
            }

            val buf = ByteArray(4096)
            val deadline = System.currentTimeMillis() + 2600
            while (System.currentTimeMillis() < deadline) {
                try {
                    val p = DatagramPacket(buf, buf.size)
                    socket.receive(p)
                    val text = String(p.data, 0, p.length, Charsets.UTF_8)
                    val ip = p.address?.hostAddress ?: continue
                    val name = parseSsdpName(text)
                    found[ip] = name ?: found[ip] ?: ""
                    Log.d(TAG, "SSDP respondió $ip ($name)")
                } catch (_: SocketTimeoutException) {
                    // Seguimos esperando hasta el deadline.
                }
            }
            found
        } catch (e: Exception) {
            Log.d(TAG, "SSDP falló: ${e.message}")
            found
        } finally {
            runCatching { socket?.close() }
            if (lock?.isHeld == true) lock.release()
        }
    }

    private fun parseSsdpName(text: String): String? {
        val server = Regex("(?i)^SERVER:\\s*(.+)$", RegexOption.MULTILINE)
            .find(text)?.groupValues?.getOrNull(1)?.trim()
        val friendly = Regex("(?i)^(?:X-)?FRIENDLY-NAME:\\s*(.+)$", RegexOption.MULTILINE)
            .find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!friendly.isNullOrBlank()) return friendly
        if (server.isNullOrBlank()) return null
        return when {
            server.contains("webOS", true) || server.contains("LGE", true) -> "Televisor LG"
            server.contains("Android", true) || server.contains("Google", true) -> "Android TV"
            else -> null
        }
    }

    // ------------------------------------------------------------------
    //  mDNS (Android TV Remote Service)
    // ------------------------------------------------------------------
    private fun mdnsDiscover(context: Context): Map<String, String> {
        val found = ConcurrentHashMap<String, String>()
        var lock: WifiManager.MulticastLock? = null
        var socket: MulticastSocket? = null
        return try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            lock = wifi.createMulticastLock("mdnsDiscovery").apply {
                setReferenceCounted(false)
                acquire()
            }

            socket = MulticastSocket(5353).apply {
                reuseAddress = true
                timeToLive = 4
                soTimeout = 900
            }
            val group = InetAddress.getByName("224.0.0.251")
            socket.joinGroup(group)

            val services = listOf("_androidtvremote2._tcp.local", "_androidtvremote._tcp.local")
            repeat(2) {
                services.forEach { service ->
                    val query = buildMdnsQuery(service)
                    runCatching {
                        socket.send(DatagramPacket(query, query.size, group, 5353))
                    }
                }
                Thread.sleep(120)
            }

            val buf = ByteArray(4096)
            val deadline = System.currentTimeMillis() + 2600
            while (System.currentTimeMillis() < deadline) {
                try {
                    val p = DatagramPacket(buf, buf.size)
                    socket.receive(p)
                    val ip = p.address?.hostAddress ?: continue
                    val text = String(p.data, 0, p.length, Charsets.ISO_8859_1)
                    found[ip] = parseMdnsName(text) ?: found[ip] ?: ""
                    Log.d(TAG, "mDNS respondió $ip (${found[ip]})")
                } catch (_: SocketTimeoutException) {
                    // Seguimos esperando hasta el deadline.
                }
            }
            found
        } catch (e: Exception) {
            Log.d(TAG, "mDNS falló: ${e.message}")
            found
        } finally {
            runCatching { socket?.leaveGroup(InetAddress.getByName("224.0.0.251")) }
            runCatching { socket?.close() }
            if (lock?.isHeld == true) lock.release()
        }
    }

    private fun buildMdnsQuery(service: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        // Header: ID=0, flags=0, QDCOUNT=1.
        out.write(byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        service.split('.').forEach { label ->
            val bytes = label.toByteArray(Charsets.UTF_8)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0)
        // QTYPE=PTR (12), QCLASS=IN (1).
        out.write(byteArrayOf(0, 12, 0, 1))
        return out.toByteArray()
    }

    /** Extrae "fn=" o "md=" del TXT del paquete mDNS, si está presente. */
    private fun parseMdnsName(packet: String): String? {
        val fn = Regex("fn=([^\\u0000-\\u001f]+)").find(packet)?.groupValues?.getOrNull(1)
        val md = Regex("md=([^\\u0000-\\u001f]+)").find(packet)?.groupValues?.getOrNull(1)
        return (fn ?: md)?.trim()?.takeIf { it.isNotBlank() }
    }

    // ------------------------------------------------------------------
    //  NsdManager (mDNS del sistema)
    // ------------------------------------------------------------------
    data class NsdHit(val name: String, val remote: Boolean)

    /**
     * Busca Android TV con el servicio mDNS del propio Android. Es la vía
     * fiable: en muchos teléfonos el sistema ocupa el puerto 5353 y el socket
     * crudo de [mdnsDiscover] no recibe nada.
     *
     *  - `_androidtvremote2._tcp`: servicio del mando de Android TV / Google TV.
     *  - `_googlecast._tcp`: lo anuncian todas las Google TV; se confirma luego
     *    por puertos porque también lo anuncian Chromecast y parlantes.
     */
    @Suppress("DEPRECATION")
    private suspend fun nsdDiscover(context: Context): Map<String, NsdHit> {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return emptyMap()
        val found = ConcurrentHashMap<String, NsdHit>()
        val pending = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()

        fun listener(type: String) = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.d(TAG, "NSD $type no arrancó: $errorCode")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                pending.trySend(info)
            }
            override fun onServiceLost(info: NsdServiceInfo) {}
        }

        try {
            for (type in listOf(ATV_SERVICE, CAST_SERVICE)) {
                val l = listener(type)
                runCatching {
                    nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l)
                    listeners.add(l)
                }.onFailure { Log.d(TAG, "NSD $type: ${it.message}") }
            }
            if (listeners.isEmpty()) return emptyMap()

            // Antes de Android 14 NsdManager solo resuelve un servicio a la vez.
            withTimeoutOrNull(NSD_WINDOW_MS) {
                for (info in pending) {
                    val resolved = withTimeoutOrNull(1500) { resolve(nsd, info) } ?: continue
                    val ip = resolved.host?.takeIf { it is Inet4Address }?.hostAddress ?: continue
                    val isRemote = resolved.serviceType.contains("androidtvremote")
                    val name = resolved.attributes?.get("fn")?.toString(Charsets.UTF_8)
                        ?.takeIf { it.isNotBlank() }
                        ?: resolved.serviceName.orEmpty()
                    val previous = found[ip]
                    found[ip] = NsdHit(
                        name = previous?.name?.takeIf { it.isNotBlank() } ?: name,
                        remote = isRemote || previous?.remote == true
                    )
                    Log.d(TAG, "NSD respondió $ip ($name, remote=$isRemote)")
                }
            }
        } finally {
            listeners.forEach { runCatching { nsd.stopServiceDiscovery(it) } }
            pending.close()
        }
        return found
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): NsdServiceInfo? =
        suspendCancellableCoroutine { cont ->
            runCatching {
                nsd.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        if (cont.isActive) cont.resume(serviceInfo)
                    }
                })
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }

    // ------------------------------------------------------------------
    //  Subredes Wi-Fi
    // ------------------------------------------------------------------
    /**
     * Prefijos /24 a escanear. La red activa puede ser la de datos móviles
     * cuando el Wi-Fi no tiene internet, así que también se miran las
     * interfaces Wi-Fi/Ethernet. Algunos teléfonos (p. ej. Xiaomi con Wi-Fi
     * dual) tienen dos interfaces Wi-Fi activas a la vez.
     */
    private fun lanPrefixes(context: Context): List<String> {
        val prefixes = LinkedHashSet<String>()
        fun add(a: java.net.InetAddress?) {
            if (a !is Inet4Address || a.isLoopbackAddress || a.isLinkLocalAddress || !isLanLike(a)) return
            val parts = a.hostAddress?.split(".") ?: return
            if (parts.size == 4) prefixes.add("${parts[0]}.${parts[1]}.${parts[2]}")
        }
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.allNetworks
                .filter { n ->
                    cm.getNetworkCapabilities(n)?.let {
                        it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                            it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    } == true
                }
                .forEach { n -> cm.getLinkProperties(n)?.linkAddresses?.forEach { add(it.address) } }
        }
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && (it.name.startsWith("wlan") || it.name.startsWith("eth")) }
                ?.forEach { iface -> iface.inetAddresses.toList().forEach { add(it) } }
        }
        return prefixes.take(2)
    }

    private fun isLanLike(ip: Inet4Address): Boolean {
        val h = ip.hostAddress ?: return false
        if (h.startsWith("100.")) {
            val second = h.split(".").getOrNull(1)?.toIntOrNull() ?: return false
            return !(second in 64..127)
        }
        if (h.startsWith("192.168.") || h.startsWith("10.")) return true
        if (h.startsWith("172.")) {
            val second = h.split(".").getOrNull(1)?.toIntOrNull() ?: return false
            return second in 16..31
        }
        return false
    }

    // ------------------------------------------------------------------
    //  Confirmación / nombres
    // ------------------------------------------------------------------
    /** Abre SSAP y registra con la clave; devuelve el modelo o null. */
    private fun probeLgName(ip: String, knownKey: String?): String? {
        if (knownKey.isNullOrBlank()) return null
        return try {
            val client = SsapClient(ip)
            val ok = client.connect(knownKey, registerTimeoutMs = 3_500) {}
            if (!ok) {
                client.disconnect()
                return null
            }
            val info = client.getSystemInfo()
            val model = info?.getAsJsonObject("deviceInfo")?.get("modelName")?.asString
            client.disconnect()
            model?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.d(TAG, "probe LG $ip: ${e.message}")
            null
        }
    }

    // ------------------------------------------------------------------
    //  Escaneo de puertos
    // ------------------------------------------------------------------
    private suspend fun scanHosts(
        ips: List<String>,
        onFound: (String) -> Unit
    ): Map<String, Set<Int>> = coroutineScope {
        val sem = kotlinx.coroutines.sync.Semaphore(96)
        ips.map { ip ->
            async(Dispatchers.IO) {
                sem.acquire()
                try {
                    val open = HashSet<Int>(3)
                    if (isPortOpen(ip, SSAP_PORT)) open.add(SSAP_PORT)
                    if (isPortOpen(ip, ATV_REMOTE_PORT)) open.add(ATV_REMOTE_PORT)
                    if (isPortOpen(ip, ATV_PAIRING_PORT)) open.add(ATV_PAIRING_PORT)
                    if (open.isNotEmpty()) {
                        onFound(ip)
                        ip to open
                    } else {
                        null
                    }
                } finally {
                    sem.release()
                }
            }
        }.awaitAll().filterNotNull().toMap()
    }

    private fun isPortOpen(ip: String, port: Int, timeoutMs: Int = CONNECT_TIMEOUT_MS): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
