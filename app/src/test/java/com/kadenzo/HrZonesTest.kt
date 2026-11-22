package com.kadenzo

import com.kadenzo.ui.HrZones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HrZonesTest {
    private val max = 181   // 220 - 39

    @Test fun sous_50_pct_pas_de_zone() = assertNull(HrZones.of(70, max))

    @Test fun zones_aux_bornes() {
        assertEquals(1, HrZones.of(91, max)!!.index)    // 50,3 %
        assertEquals(2, HrZones.of(109, max)!!.index)   // 60,2 %
        assertEquals(3, HrZones.of(127, max)!!.index)   // 70,2 %
        assertEquals(4, HrZones.of(145, max)!!.index)   // 80,1 %
        assertEquals(5, HrZones.of(163, max)!!.index)   // 90,1 %
    }

    @Test fun la_zone_2_est_brule_graisse() = assertEquals("Brûle-graisse", HrZones.of(122, max)!!.name)

    @Test fun au_dela_du_max_reste_zone_5() = assertEquals(5, HrZones.of(190, max)!!.index)
}
