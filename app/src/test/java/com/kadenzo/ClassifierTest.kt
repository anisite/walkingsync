package com.kadenzo

import com.kadenzo.ble.Classifier
import com.kadenzo.ble.Kind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

private fun u(v: Int) = UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v))

/** Cas tirés du scan réel fait chez l'utilisateur. */
class ClassifierTest {
    @Test fun tapis_kingsmith_annonce_fe00() =
        assertEquals(Kind.Treadmill, Classifier.classify("RE", listOf(u(0xFE00))).kind)

    @Test fun velo_ftms_avec_services_cyclisme_n_est_pas_un_tapis() =
        assertEquals(Kind.Machine, Classifier.classify("RQ002", listOf(u(0x1816), u(0x1818), u(0x1826))).kind)

    @Test fun ftms_seul_est_un_tapis_probable() =
        assertEquals(Kind.Treadmill, Classifier.classify("Machine", listOf(u(0x1826))).kind)

    @Test fun service_frequence_cardiaque() =
        assertEquals(Kind.HeartRate, Classifier.classify(null, listOf(u(0x180D))).kind)

    @Test fun montre_huawei_reconnue_par_son_nom() =
        assertEquals(Kind.HeartRate, Classifier.classify("HUAWEI Band HR-F63", emptyList()).kind)

    @Test fun televiseur_et_barre_de_son_ignores() {
        assertEquals(Kind.Other, Classifier.classify("[TV] Samsung 6 Series (55)", emptyList()).kind)
        assertEquals(Kind.Other, Classifier.classify("[AV] Samsung Soundbar MS650", emptyList()).kind)
        assertEquals(Kind.Other, Classifier.classify("Quest 3", listOf(u(0xFEB8))).kind)
        assertEquals(Kind.Other, Classifier.classify("Chipolo POP", emptyList()).kind)
    }
}
