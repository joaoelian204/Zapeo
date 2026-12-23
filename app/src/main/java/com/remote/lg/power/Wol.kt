package com.remote.lg.power

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Wake-on-LAN: paquete mágico UDP para despertar la TV cuando está en espera.
 * Requiere que la TV tenga activado "Mobile TV On" / "Encendido por Wi-Fi".
 */
object Wol {

    fun send(mac: String, tvIp: String): Boolean {
        val clean = mac.replace(Regex("[^0-9A-Fa-f]"), "")
        if (clean.length != 12) return false

        val macBytes = ByteArray(6) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (repeat in 0 until 16) {
            macBytes.copyInto(packet, 6 + repeat * 6)
        }

        val subnet = tvIp.substringBeforeLast('.', "")
            .takeIf { it.isNotBlank() }
            ?.plus(".255")
        val targets = listOfNotNull("255.255.255.255", subnet).distinct()

        return runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                targets.forEach { host ->
                    val address = InetAddress.getByName(host)
                    val datagram = DatagramPacket(packet, packet.size, address, 9)
                    socket.send(datagram)
                    socket.send(datagram)
                }
            }
            true
        }.getOrDefault(false)
    }
}
