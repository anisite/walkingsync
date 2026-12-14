package com.kadenzo.ble

import java.util.UUID

data class TreadmillSample(
    val speedKmh: Double,
    val distanceM: Double?,   // compteur du tapis (m), null si non fourni
    val elapsedS: Int?,
    val steps: Int?,
)

/**
 * Mesures d'un rameur. Un champ null = absent de la trame : certains rameurs répartissent les champs
 * sur plusieurs notifications, qu'on fusionne avec [over].
 */
data class RowerSample(
    val strokeRate: Double? = null,   // coups par minute
    val strokes: Int? = null,         // compteur de coups
    val distanceM: Double? = null,    // compteur de distance (m)
    val paceS: Int? = null,           // allure : secondes pour 500 m
    val powerW: Int? = null,
    val kcal: Int? = null,            // compteur d'énergie du rameur
    val resistance: Int? = null,
    val elapsedS: Int? = null,
) {
    /** Complète cette trame avec les dernières valeurs connues. */
    fun over(old: RowerSample?) = if (old == null) this else RowerSample(
        strokeRate ?: old.strokeRate, strokes ?: old.strokes, distanceM ?: old.distanceM, paceS ?: old.paceS,
        powerW ?: old.powerW, kcal ?: old.kcal, resistance ?: old.resistance, elapsedS ?: old.elapsedS,
    )
}

private fun uuid16(v: Int) = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v))

object Uuids {
    val FTMS_SERVICE = uuid16(0x1826)
    val FTMS_TREADMILL_DATA = uuid16(0x2ACD)
    val FTMS_ROWER_DATA = uuid16(0x2AD1)
    val FTMS_RESISTANCE_RANGE = uuid16(0x2AD6)
    val FTMS_FEATURE = uuid16(0x2ACC)      // capacités de la machine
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

/** Fitness Machine Service, caractéristique « Rower Data » (0x2AD1). */
object FtmsRower {
    fun parse(d: ByteArray): RowerSample? {
        val r = Reader(d)
        if (!r.has(2)) return null
        val flags = r.u16()
        fun on(bit: Int) = flags and (1 shl bit) != 0
        var rate: Double? = null; var strokes: Int? = null; var dist: Double? = null; var pace: Int? = null
        var power: Int? = null; var resistance: Int? = null; var kcal: Int? = null; var elapsed: Int? = null

        // Bit 0 à zéro : la cadence et le nombre de coups sont présents (sens inversé par rapport aux autres bits).
        if (!on(0)) { if (!r.has(3)) return null; rate = r.u8() * 0.5; strokes = r.u16() }
        if (on(1)) { if (!r.has(1)) return null; r.skip(1) }                                  // cadence moyenne
        if (on(2)) { if (!r.has(3)) return null; dist = r.u24().toDouble() }                  // m
        if (on(3)) { if (!r.has(2)) return null; pace = r.u16().takeIf { it != 0xFFFF } }     // s / 500 m
        if (on(4)) { if (!r.has(2)) return null; r.skip(2) }                                  // allure moyenne
        if (on(5)) { if (!r.has(2)) return null; power = r.u16().toShort().toInt() }          // W
        if (on(6)) { if (!r.has(2)) return null; r.skip(2) }                                  // puissance moyenne
        if (on(7)) { if (!r.has(2)) return null; resistance = r.u16().toShort().toInt() }
        if (on(8)) { if (!r.has(5)) return null; kcal = r.u16().takeIf { it != 0xFFFF }; r.skip(3) }
        if (on(9)) { if (!r.has(1)) return null; r.skip(1) }                                  // FC du rameur
        if (on(10)) { if (!r.has(1)) return null; r.skip(1) }                                 // métabolique
        if (on(11)) { if (!r.has(2)) return null; elapsed = r.u16() }                         // s
        return RowerSample(rate, strokes, dist, pace, power, kcal, resistance, elapsed)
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
    /** Niveau de résistance cible (la machine reçoit des dixièmes, sur un octet). */
    fun resistance(level: Int) = byteArrayOf(0x04, (level * 10).coerceIn(0, 255).toByte())
    /** Lit « Supported Resistance Level Range » (minimum, maximum, pas, en dixièmes) ; null si illisible. */
    fun resistanceRange(d: ByteArray): IntRange? {
        if (d.size < 4) return null
        fun s16(i: Int) = ((d[i].toInt() and 0xFF) or (d[i + 1].toInt() shl 8))
        val min = s16(0) / 10
        val max = s16(2) / 10
        return if (min >= 0 && max > min) min..max else null
    }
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
