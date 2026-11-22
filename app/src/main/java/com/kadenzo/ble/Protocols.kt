package com.kadenzo.ble

import java.util.UUID

data class TreadmillSample(
    val speedKmh: Double,
    val distanceM: Double?,   // compteur du tapis (m), null si non fourni
    val elapsedS: Int?,
    val steps: Int?,
)

private fun uuid16(v: Int) = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v))

object Uuids {
    val FTMS_SERVICE = uuid16(0x1826)
    val FTMS_TREADMILL_DATA = uuid16(0x2ACD)
    val FTMS_CONTROL = uuid16(0x2AD9)      // Fitness Machine Control Point
    val HR_SERVICE = uuid16(0x180D)
    val HR_MEASUREMENT = uuid16(0x2A37)
    val KS_SERVICE = uuid16(0xFE00)      // protocole propriétaire KingSmith / WalkingPad
    val KS_NOTIFY = uuid16(0xFE01)
    val KS_WRITE = uuid16(0xFE02)
    val CCCD = uuid16(0x2902)
    val GAP_SERVICE = uuid16(0x1800)
    val DEVICE_NAME = uuid16(0x2A00)      // nom complet de l'appareil
    val DIS_SERVICE = uuid16(0x180A)
    val MODEL_NUMBER = uuid16(0x2A24)
    val MANUFACTURER = uuid16(0x2A29)
}

private class Reader(val d: ByteArray) {
    var i = 0
    fun has(n: Int) = i + n <= d.size
    fun u8(): Int = d[i++].toInt() and 0xFF
    fun u16(): Int { val v = (d[i].toInt() and 0xFF) or ((d[i + 1].toInt() and 0xFF) shl 8); i += 2; return v }
    fun u24(): Int { val v = u16() or ((d[i].toInt() and 0xFF) shl 16); i += 1; return v }
    fun skip(n: Int) { i += n }
}

/** Fitness Machine Service, caractéristique « Treadmill Data » (0x2ACD). */
object Ftms {
    fun parse(d: ByteArray): TreadmillSample? {
        val r = Reader(d)
        if (!r.has(2)) return null
        val flags = r.u16()
        var speed = 0.0
        var dist: Double? = null
        var elapsed: Int? = null

        if ((flags and 0x0001) == 0) { if (!r.has(2)) return null; speed = r.u16() * 0.01 }  // km/h
        if ((flags and 0x0002) != 0) { if (!r.has(2)) return null; r.skip(2) }               // vitesse moyenne
        if ((flags and 0x0004) != 0) { if (!r.has(3)) return null; dist = r.u24().toDouble() } // m
        if ((flags and 0x0008) != 0) { if (!r.has(4)) return null; r.skip(4) }               // inclinaison
        if ((flags and 0x0010) != 0) { if (!r.has(4)) return null; r.skip(4) }               // dénivelé
        if ((flags and 0x0020) != 0) { if (!r.has(1)) return null; r.skip(1) }               // allure inst.
        if ((flags and 0x0040) != 0) { if (!r.has(1)) return null; r.skip(1) }               // allure moy.
        if ((flags and 0x0080) != 0) { if (!r.has(5)) return null; r.skip(5) }               // énergie
        if ((flags and 0x0100) != 0) { if (!r.has(1)) return null; r.skip(1) }               // FC du tapis
        if ((flags and 0x0200) != 0) { if (!r.has(1)) return null; r.skip(1) }               // métabolique
        if ((flags and 0x0400) != 0) { if (!r.has(2)) return null; elapsed = r.u16() }       // s
        return TreadmillSample(speed, dist, elapsed, null)
    }
}

/**
 * Protocole propriétaire WalkingPad (service 0xFE00), d'après le travail de la communauté
 * (bibliothèque ph4-walkingpad). Les décalages ci-dessous viennent de ma connaissance de ce
 * protocole et n'ont pas été testés sur ton tapis : à valider avec un vrai tapis.
 */
class WalkingPadProtocol {
    companion object {
        /** Demande l'état courant du tapis. */
        val QUERY = frame(0x00, 0x00)

        /** Trame : F7 A2 <commande…> <somme de contrôle> FD (somme des octets entre F7 et la somme, modulo 256). */
        private fun frame(vararg body: Int): ByteArray {
            val inner = intArrayOf(0xA2) + body
            val crc = inner.sum() and 0xFF
            return (intArrayOf(0xF7) + inner + crc + 0xFD).map { it.toByte() }.toByteArray()
        }

        /** Mode : 0 auto, 1 manuel, 2 veille. Les commandes de vitesse exigent le mode manuel. */
        fun mode(m: Int) = frame(0x02, m)
        fun start() = frame(0x04, 0x01)
        /** Vitesse en dixièmes de km/h (0 = arrêt). */
        fun speed(tenths: Int) = frame(0x01, tenths.coerceIn(0, 60))
    }

    private var buf = ByteArray(0)

    /** Les paquets peuvent arriver coupés en plusieurs notifications : on les recolle. */
    fun feed(chunk: ByteArray): List<TreadmillSample> {
        buf += chunk
        val out = mutableListOf<TreadmillSample>()
        while (true) {
            val start = buf.indexOfFirst { it == 0xF8.toByte() }
            if (start < 0) { buf = ByteArray(0); break }
            if (start > 0) buf = buf.copyOfRange(start, buf.size)
            val end = (13 until buf.size).firstOrNull { buf[it] == 0xFD.toByte() } ?: break
            val packet = buf.copyOfRange(0, end + 1)
            buf = buf.copyOfRange(end + 1, buf.size)
            parse(packet)?.let(out::add)
        }
        if (buf.size > 256) buf = ByteArray(0)
        return out
    }

    private fun be24(d: ByteArray, o: Int) =
        ((d[o].toInt() and 0xFF) shl 16) or ((d[o + 1].toInt() and 0xFF) shl 8) or (d[o + 2].toInt() and 0xFF)

    private fun parse(d: ByteArray): TreadmillSample? {
        if (d.size < 14 || d[1] != 0xA2.toByte()) return null
        val speed = (d[3].toInt() and 0xFF) / 10.0   // km/h
        val seconds = be24(d, 5)
        val distance = be24(d, 8) * 10.0              // unités de 10 m
        val steps = be24(d, 11)
        return TreadmillSample(speed, distance, seconds, steps)
    }
}

/** Commandes FTMS (Fitness Machine Control Point). */
object FtmsCmd {
    val REQUEST_CONTROL = byteArrayOf(0x00)
    val START = byteArrayOf(0x07)
    val STOP = byteArrayOf(0x08, 0x01)
    /** Vitesse cible, en 0,01 km/h. */
    fun speed(kmh: Double): ByteArray {
        val v = (kmh * 100).toInt().coerceIn(0, 0xFFFF)
        return byteArrayOf(0x02, (v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())
    }
}

object HeartRateParser {
    /** Caractéristique « Heart Rate Measurement » (0x2A37). */
    fun parse(d: ByteArray): Int? {
        if (d.size < 2) return null
        val sixteen = (d[0].toInt() and 0x01) != 0
        return if (sixteen) {
            if (d.size < 3) null else (d[1].toInt() and 0xFF) or ((d[2].toInt() and 0xFF) shl 8)
        } else d[1].toInt() and 0xFF
    }
}
