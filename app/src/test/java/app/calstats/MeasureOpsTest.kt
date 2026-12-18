package app.calstats

import app.calstats.work.BodyMeasure
import app.calstats.work.HealthProfile
import app.calstats.work.MeasureOps
import app.calstats.work.PersonSize
import app.calstats.work.Workspace
import org.junit.Assert.assertEquals
import org.junit.Test

class MeasureOpsTest {
    @Test fun measureCreatesOrUpdatesMeAndKeepsOtherSizes() {
        val me = PersonSize("p", "Я", clothing = "48", shoes = "42", chest = "90", waist = "80", height = "170")
        val w = Workspace(meName = "Я", personSizes = listOf(me), healthProfile = HealthProfile(heightCm = 176, weightKg = 74.0))
        val out = MeasureOps.add(
            w,
            BodyMeasure("m", "2026-12-18", chest = "96", waist = "78", hips = "100", neck = "39", foot = "27"),
        )
        assertEquals(listOf("m"), out.bodyMeasures.map { it.id })
        assertEquals(1, out.personSizes.size)
        val p = out.personSizes.first()
        assertEquals("48", p.clothing)
        assertEquals("42", p.shoes)
        assertEquals("96", p.chest)
        assertEquals("78", p.waist)
        assertEquals("100", p.hips)
        assertEquals("27", p.foot)
        assertEquals("176", p.height)
        // старый замер не трогаем, если поле в новом пустое
        assertEquals("39", p.neck)
    }

    @Test fun firstMeasureCreatesPerson() {
        val out = MeasureOps.add(Workspace(), BodyMeasure("m", "2026-12-18", chest = "95", waist = "77"))
        assertEquals(1, out.personSizes.size)
        assertEquals("Я", out.personSizes.first().name)
        assertEquals("95", out.personSizes.first().chest)
    }
}
