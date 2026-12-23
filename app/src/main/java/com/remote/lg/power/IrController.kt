package com.remote.lg.power

import android.content.Context
import android.hardware.ConsumerIrManager

/** Marcas con códigos IR conocidos. */
enum class IrBrand(val label: String) {
    LG("LG"),
    SAMSUNG("Samsung"),
    SONY("Sony"),
    XIAOMI("Xiaomi / Mi TV"),
    TCL("TCL"),
    PHILIPS("Philips"),
    HISENSE("Hisense"),
    GENERIC("Genérica (NEC LG)")
}

/**
 * Emisor infrarrojo del teléfono (ConsumerIrManager).
 *
 * Detecta el hardware automáticamente con hasIrEmitter(). Los televisores
 * usan distintos protocolos: NEC (LG, Samsung, Xiaomi, TCL, Hisense),
 * SIRC (Sony) y RC5 (Philips). Todos se codifican aquí.
 */
class IrController(context: Context) {

    private val manager =
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    val isAvailable: Boolean =
        runCatching { manager?.hasIrEmitter() == true }.getOrDefault(false)

    // ------------------------------------------------------------------
    //  Encendido / apagado por marca
    // ------------------------------------------------------------------

    fun powerOn(brand: IrBrand): Boolean = when (brand) {
        IrBrand.LG -> sendNec(0x20DF23DCL)
        IrBrand.SAMSUNG -> sendNec(0xE0E09966L)
        IrBrand.SONY -> sendSirc(0x15)
        IrBrand.XIAOMI -> sendNec(0x86793CC3L)
        IrBrand.TCL -> sendNec(0x57E318E7L)
        IrBrand.PHILIPS -> sendRc5(0x0C)
        IrBrand.HISENSE -> sendNec(0x20DF23DCL)
        IrBrand.GENERIC -> sendNec(0x20DF23DCL)
    }

    fun powerOff(brand: IrBrand): Boolean = when (brand) {
        IrBrand.LG -> sendNec(0x20DFA35CL)
        IrBrand.SAMSUNG -> sendNec(0xE0E019E6L)
        IrBrand.SONY -> sendSirc(0x15)
        IrBrand.XIAOMI -> sendNec(0x86793CC3L)
        IrBrand.TCL -> sendNec(0x57E318E7L)
        IrBrand.PHILIPS -> sendRc5(0x0C)
        IrBrand.HISENSE -> sendNec(0x20DFA35CL)
        IrBrand.GENERIC -> sendNec(0x20DFA35CL)
    }

    fun powerToggle(brand: IrBrand): Boolean = when (brand) {
        IrBrand.LG, IrBrand.HISENSE, IrBrand.GENERIC -> sendNec(0x20DF10EFL)
        IrBrand.SAMSUNG -> sendNec(0xE0E040BFL)
        IrBrand.SONY -> sendSirc(0x15)
        IrBrand.XIAOMI -> sendNec(0x86793CC3L)
        IrBrand.TCL -> sendNec(0x57E318E7L)
        IrBrand.PHILIPS -> sendRc5(0x0C)
    }

    // ------------------------------------------------------------------
    //  Prueba de códigos alternativos (cuando el código principal falla)
    // ------------------------------------------------------------------

    private val probeIndex = mutableMapOf<IrBrand, Int>()

    /**
     * Envía el siguiente código de encendido/apagado de la marca y devuelve
     * el número probado (1..N). Al terminar la lista vuelve a empezar.
     */
    fun probeNextPower(brand: IrBrand): Int {
        val codes = probeCodes(brand)
        val index = (probeIndex[brand] ?: 0) % codes.size
        codes[index].invoke()
        probeIndex[brand] = index + 1
        return index + 1
    }

    fun probeCount(brand: IrBrand): Int = probeCodes(brand).size

    /** Número (1..N) del código que se enviará la próxima vez. */
    fun nextProbeIndex(brand: IrBrand): Int =
        ((probeIndex[brand] ?: 0) % probeCodes(brand).size) + 1

    private fun probeCodes(brand: IrBrand): List<() -> Boolean> = when (brand) {
        IrBrand.LG, IrBrand.HISENSE, IrBrand.GENERIC -> listOf(
            { sendNec(0x20DF10EFL) },
            { sendNec(0x20DF23DCL) },
            { sendNec(0x20DFA35CL) }
        )
        IrBrand.SAMSUNG -> listOf(
            { sendNec(0xE0E040BFL) },
            { sendNec(0xE0E09966L) },
            { sendNec(0xE0E019E6L) }
        )
        IrBrand.SONY -> listOf(
            { sendSirc(0x15) },
            { sendSirc(0x2F) }
        )
        IrBrand.XIAOMI, IrBrand.TCL -> listOf(
            { sendNec(0x86793CC3L) },
            { sendNec(0x57E318E7L) }
        )
        IrBrand.PHILIPS -> listOf(
            { sendRc5(0x0C) },
            { sendRc5(0x0D) }
        )
    }

    fun volumeUp(brand: IrBrand): Boolean = when (brand) {
        IrBrand.SAMSUNG -> sendNec(0xE0E0E01FL)
        IrBrand.SONY -> sendSirc(0x12)
        IrBrand.PHILIPS -> sendRc5(0x10)
        else -> sendNec(0x20DF40BFL)
    }

    fun volumeDown(brand: IrBrand): Boolean = when (brand) {
        IrBrand.SAMSUNG -> sendNec(0xE0E0D02FL)
        IrBrand.SONY -> sendSirc(0x13)
        IrBrand.PHILIPS -> sendRc5(0x11)
        else -> sendNec(0x20DFC03FL)
    }

    fun mute(brand: IrBrand): Boolean = when (brand) {
        IrBrand.SAMSUNG -> sendNec(0xE0E0F00FL)
        IrBrand.SONY -> sendSirc(0x14)
        IrBrand.PHILIPS -> sendRc5(0x0D)
        else -> sendNec(0x20DF906FL)
    }

    fun channelUp(brand: IrBrand): Boolean = when (brand) {
        IrBrand.SAMSUNG -> sendNec(0xE0E048B7L)
        else -> sendNec(0x20DF00FFL)
    }

    fun channelDown(brand: IrBrand): Boolean = when (brand) {
        IrBrand.SAMSUNG -> sendNec(0xE0E008F7L)
        else -> sendNec(0x20DF807FL)
    }

    // ------------------------------------------------------------------
    //  Transmisión
    // ------------------------------------------------------------------

    fun sendNec(code: Long): Boolean = send(38_000, NecEncoder.encode(code))

    /** Sony SIRC 12 bits a 40 kHz. */
    fun sendSirc(code: Int): Boolean {
        val pattern = ArrayList<Int>()
        pattern.add(2400) // header mark
        pattern.add(600)  // header space
        for (i in 0 until 12) {
            val bit = (code shr i) and 1
            pattern.add(600)
            pattern.add(if (bit == 1) 1200 else 600)
        }
        pattern.add(600)   // último mark
        pattern.add(25_000) // gap hasta completar ~45 ms
        return send(40_000, pattern.toIntArray())
    }

    /** Philips RC5 (14 bits, Manchester, 36 kHz). */
    fun sendRc5(command: Int, address: Int = 0): Boolean {
        val bits = ArrayList<Int>(14)
        bits.add(1)             // start
        bits.add(0)             // field (comando < 64)
        bits.add(0)             // toggle
        for (i in 4 downTo 0) bits.add((address shr i) and 1)
        for (i in 5 downTo 0) bits.add((command shr i) and 1)

        // Manchester: el bit de inicio es mark+space; después "1" = space+mark
        // y "0" = mark+space. Se fusionan niveles iguales consecutivos.
        val levels = ArrayList<Boolean>(32)
        levels.add(true)
        levels.add(false)
        for (i in 1 until bits.size) {
            if (bits[i] == 1) {
                levels.add(false)
                levels.add(true)
            } else {
                levels.add(true)
                levels.add(false)
            }
        }

        val pattern = ArrayList<Int>()
        var current = levels[0]
        var duration = 0
        levels.forEach { level ->
            if (level == current) {
                duration += 889
            } else {
                pattern.add(duration)
                current = level
                duration = 889
            }
        }
        pattern.add(duration)
        pattern.add(89_000) // gap
        return send(36_000, pattern.toIntArray())
    }

    fun send(frequencyHz: Int, pattern: IntArray): Boolean {
        val m = manager ?: return false
        if (!isAvailable) return false
        return runCatching {
            m.transmit(frequencyHz, pattern)
            true
        }.getOrDefault(false)
    }
}

/** Codifica un código NEC de 32 bits en el patrón on/off que espera ConsumerIrManager. */
object NecEncoder {
    private const val LEADER_ON = 9000
    private const val LEADER_OFF = 4500
    private const val BIT_ON = 560
    private const val ZERO_OFF = 560
    private const val ONE_OFF = 1690
    private const val STOP = 560
    private const val GAP = 40_000

    fun encode(code: Long): IntArray {
        val pattern = ArrayList<Int>(2 + 64 + 2)
        pattern.add(LEADER_ON)
        pattern.add(LEADER_OFF)
        for (i in 0 until 32) {
            val bit = (code shr i) and 1L
            pattern.add(BIT_ON)
            pattern.add(if (bit == 1L) ONE_OFF else ZERO_OFF)
        }
        pattern.add(STOP)
        pattern.add(GAP)
        return pattern.toIntArray()
    }
}
