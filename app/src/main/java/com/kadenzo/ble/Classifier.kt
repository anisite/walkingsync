package com.kadenzo.ble

import java.util.UUID

enum class Kind { Treadmill, Rower, HeartRate, Machine, Other }

data class Guess(val kind: Kind, val reason: String)

private fun u16(v: Int) = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v))

/**
 * Devine le type d'un appareil Bluetooth d'après son annonce : services (le plus fiable), puis nom.
 * Ne fait que deviner : le type est confirmé après connexion, quand on voit les services réels.
 */
object Classifier {
    private val FTMS = u16(0x1826)
    private val KS = u16(0xFE00)
    private val HR = u16(0x180D)
    private val CYCLING_SPEED = u16(0x1816)
    private val CYCLING_POWER = u16(0x1818)

    private val treadmillNames = listOf("walkingpad", "kingsmith", "ks-")
    private val rowerNames = listOf("q1s", "rower", "rameur", "mrk-r", "merach-r")
    private val hrNames = listOf("huawei band", "huawei watch", "band ", "watch", "heart", "hrm", "polar", "tickr", "garmin", "coospo", "mi smart band", "amazfit")

    fun classify(name: String?, services: List<UUID>): Guess {
        val n = name?.lowercase().orEmpty()

        // 1. Les services annoncés sont les indices les plus solides.
        if (HR in services) return Guess(Kind.HeartRate, "Diffuse la fréquence cardiaque (service 180D)")
        if (KS in services) return Guess(Kind.Treadmill, "Protocole de tapis KingSmith (service FE00)")
        // Un rameur annonce le même service qu'un tapis (FTMS) : seul son nom permet de les distinguer avant connexion.
        if (rowerNames.any { n.contains(it) }) return Guess(Kind.Rower, "Le nom ressemble à un rameur")
        if (FTMS in services) {
            return if (CYCLING_SPEED in services || CYCLING_POWER in services)
                Guess(Kind.Machine, "Appareil de sport avec cyclisme (vélo ou home-trainer ?)")
            else Guess(Kind.Treadmill, "Appareil de sport standard FTMS (tapis ?)")
        }

        // 2. Sinon, le nom : moins fiable.
        if (treadmillNames.any { n.contains(it) }) return Guess(Kind.Treadmill, "Le nom ressemble à un tapis")
        if (hrNames.any { n.contains(it) }) return Guess(Kind.HeartRate, "Le nom ressemble à une montre (active « Diffusion FC »)")

        return Guess(Kind.Other, "Autre appareil Bluetooth")
    }
}
