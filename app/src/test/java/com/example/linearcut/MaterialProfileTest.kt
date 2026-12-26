package com.example.linearcut

import com.example.linearcut.solver.Group
import com.example.linearcut.solver.INCH
import com.example.linearcut.solver.InputValidator
import com.example.linearcut.solver.Lengths
import com.example.linearcut.solver.MAX_LENGTH
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.StockRow
import com.example.linearcut.solver.UnitKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialProfileTest {
    @Test fun exactDimensionsAndPurchaseLengthsRoundTripWithoutInventoryOrPrices() {
        val g = Group(
            "group",
            "Steel",
            1234567,
            2,
            3,
            4,
            listOf(PartRow("part", "secret part", 123, 2)),
            listOf(
                StockRow("existing", "secret inventory", 777, Origin.EXISTING, 5),
                StockRow("purchase", "secret supplier", 6000 * MM, Origin.PURCHASE, 9, 123),
                StockRow("duplicate", "different supplier", 6000 * MM, Origin.PURCHASE, null, 999)
            )
        )
        val profile = MaterialProfile.fromGroup("profile", "Preset", g)
        assertEquals(listOf(6000 * MM), profile.purchaseLengths)
        val json = MaterialProfileJson.encode(listOf(profile))
        assertEquals(listOf(profile), MaterialProfileJson.decode(json))
        assertFalse(json.contains("secret"))
        assertFalse(json.contains("price"))
        assertFalse(json.contains("quantity"))
        assertEquals(1234567L, profile.kerf)
    }

    @Test fun applyingProfilePreservesIdentityPartsAndStockAndAddsOnlyMissingPurchaseLengths() {
        val p = newProject(true)
        val original = p.groups.single().let { g ->
            g.copy(
                stock =
                    g.stock + StockRow("existing", "Existing", 4000 * MM, Origin.EXISTING, 3)
            )
        }
        val profile = MaterialProfile("preset", "Preset", "Aluminium", 100, 200, 300, 400, listOf(6000 * MM, 4000 * MM))
        var serial = 0
        val applied = profile.applyTo(original) { "new-${serial++}" }
        assertEquals(original.id, applied.id)
        assertEquals(original.parts, applied.parts)
        assertEquals(original.stock, applied.stock.take(original.stock.size))
        assertEquals(StockRow("new-0", "", 4000 * MM, Origin.PURCHASE, null, null), applied.stock.last())
        assertEquals("Aluminium", applied.label)
        assertEquals(100L, applied.kerf)
        assertEquals(200L, applied.startTrim)
        assertEquals(300L, applied.endTrim)
        assertEquals(400L, applied.threshold)
        assertEquals(applied, profile.applyTo(applied) { error("Repeated application must not duplicate stock") })
        assertNull(InputValidator.structuralError(p.copy(groups = listOf(applied))))
    }

    @Test fun newGroupIsAnIndependentTemplateCopyWithExactDimensions() {
        val profile =
            MaterialProfile(
                "preset",
                "Pipe",
                "Aluminium",
                parseProfileMm("3,175"),
                2,
                3,
                4,
                listOf(parseProfileMm("3048"))
            )
        var serial = 0
        val original = newProject(true)
        val group = profile.newGroup { "new-${serial++}" }
        assertEquals("0.125", Lengths.display(group.kerf, UnitKind.INCH))
        assertEquals("120", Lengths.display(group.stock.single().length, UnitKind.INCH))
        assertTrue(group.parts.isEmpty())
        assertNull(group.stock.single().quantity)
        assertNull(group.stock.single().price)
        assertEquals(Origin.PURCHASE, group.stock.single().origin)
        assertNull(InputValidator.structuralError(original.copy(groups = original.groups + group)))
        val changed = profile.copy(material = "Updated", kerf = 99).newGroup { "new-${serial++}" }
        assertEquals("Aluminium", group.label)
        assertNotEquals(group.id, changed.id)
        assertNotEquals(group.stock.single().id, changed.stock.single().id)
    }

    @Test fun profileMillimetreEntryPreservesNanometresAndRejectsInvalidValues() {
        assertEquals(1L, parseProfileMm("0.000001"))
        assertEquals(3_175_000L, parseProfileMm("3,175"))
        assertEquals(MAX_LENGTH, parseProfileMm("20000"))
        for (value in listOf("-1", "0.0000001", "20000.000001", "1,2.3", "1e2", "")) {
            assertTrue(value, runCatching { parseProfileMm(value) }.isFailure)
        }
    }

    @Test fun rejectsInvalidAndAmbiguousProfiles() {
        val profile = MaterialProfile("profile", "Preset", "Steel", 0, 0, 0, 0, listOf(1))
        assertFalse(profile.copy(purchaseLengths = listOf(0)).valid())
        assertFalse(profile.copy(purchaseLengths = listOf(1, 1)).valid())
        assertFalse(profile.copy(kerf = -1).valid())
        assertFalse(profile.copy(name = " ").valid())
        assertTrue(
            runCatching {
                MaterialProfileJson.encode(listOf(profile, profile.copy(id = "2", name = "PRESET")))
            }.isFailure
        )
        val json = MaterialProfileJson.encode(listOf(profile))
        assertTrue(runCatching { MaterialProfileJson.decode(json.replace("\"schema\":1", "\"schema\":2")) }.isFailure)
        assertTrue(runCatching { MaterialProfileJson.decode(json.replace("\"kerfNm\":0", "\"kerfNm\":0.5")) }.isFailure)
    }
}
