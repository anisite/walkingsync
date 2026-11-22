package com.kadenzo

import com.kadenzo.session.FrenchText
import org.junit.Assert.assertEquals
import org.junit.Test

class FrenchTextTest {
    @Test fun petits_nombres() {
        assertEquals("zéro", FrenchText.toWords(0))
        assertEquals("seize", FrenchText.toWords(16))
        assertEquals("vingt et un", FrenchText.toWords(21))
        assertEquals("trente-deux", FrenchText.toWords(32))
        assertEquals("soixante et onze", FrenchText.toWords(71))
        assertEquals("soixante-quinze", FrenchText.toWords(75))
        assertEquals("quatre-vingts", FrenchText.toWords(80))
        assertEquals("quatre-vingt-un", FrenchText.toWords(81))
        assertEquals("quatre-vingt-cinq", FrenchText.toWords(85))
        assertEquals("quatre-vingt-dix-sept", FrenchText.toWords(97))
    }

    @Test fun centaines() {
        assertEquals("cent", FrenchText.toWords(100))
        assertEquals("cent huit", FrenchText.toWords(108))
        assertEquals("cent vingt", FrenchText.toWords(120))
        assertEquals("deux cents", FrenchText.toWords(200))
        assertEquals("deux cent un", FrenchText.toWords(201))
        assertEquals("trois cent quatre-vingts", FrenchText.toWords(380))
        assertEquals("six cents", FrenchText.toWords(600))
    }

    @Test fun milliers() {
        assertEquals("mille", FrenchText.toWords(1000))
        assertEquals("deux mille cinq", FrenchText.toWords(2005))
    }

    @Test fun phrases_de_la_seance() {
        assertEquals("Intervalle deux sur quatre. cent huit watts, cadence quatre-vingt-cinq.",
            FrenchText.normalize("Intervalle 2 sur 4. 108 watts, cadence 85."))
        assertEquals("Prochain effort à soixante watts.", FrenchText.normalize("Prochain effort à 60 watts."))
        assertEquals("Séance terminée. Bravo!", FrenchText.normalize("Séance terminée. Bravo!"))
    }
}
