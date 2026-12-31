package com.example.linearcut.solver

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartImportTest {
    @Test fun mapsReorderedColumnsAndPreservesDuplicates() {
        val input = "\uFEFFQty,Ignore,Name,Size\r\n2,x,\"A, B\",200.5\r\n2,y,\"A, B\",200.5"
        val p = PartImport.parts(input, UnitKind.MM, mapping = PartImport.Mapping(2, 3, 0))
        assertTrue(p.errors.isEmpty(), p.errors.toString())
        assertEquals(listOf(2, 2), p.rows.map { it.quantity })
        assertEquals(listOf(200_500_000L, 200_500_000L), p.rows.map { it.length })
        assertEquals(listOf("A, B", "A, B"), p.rows.map { it.label })
        assertNotEquals(p.rows[0].id, p.rows[1].id)
    }

    @Test fun headerlessTsvOptionalLabelAndExactInches() {
        val p = PartImport.parts("1 1/8\t3\n2\t1", UnitKind.INCH, '\t', PartImport.Mapping(null, 0, 1), false)
        assertTrue(p.errors.isEmpty())
        assertEquals(28_575_000L, p.rows.first().length)
        assertEquals("", p.rows.first().label)
    }

    @Test fun explicitSemicolonDecimalCommaAndExactAccounting() {
        val input = "\uFEFFКількість;Мітка;Довжина\r\n" +
            "2;\"Стійка; ліва\";1250,5\r\n" +
            "1;\"Стійка \"\"права\"\"\";1250,5\r\n" +
            "1;Перекладина;2200,25"
        val preview = PartImport.parts(input, UnitKind.MM, ';', PartImport.Mapping(1, 2, 0), true, ',')
        assertTrue(preview.errors.isEmpty(), preview.errors.toString())
        assertEquals(listOf("Стійка; ліва", "Стійка \"права\"", "Перекладина"), preview.rows.map { it.label })
        assertEquals(3, preview.rows.map { it.id }.distinct().size)
        val group =
            Group(
                "g",
                "Steel",
                3 * MM,
                5 * MM,
                5 * MM,
                300 * MM,
                preview.rows,
                listOf(StockRow("s", "6m", 6000 * MM, Origin.EXISTING, 1))
            )
        val project = Project("p", "Fixture", UnitKind.MM, null, 0, listOf(group))
        val plan = Solver.solve(project, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan!!
        assertEquals(Outcome.OPTIMAL, plan.outcome)
        assertNull(PlanValidator.validate(project, plan))
        assertEquals(1, plan.totals.count)
        assertEquals(5_951_750_000L, plan.totals.finished)
        assertEquals(12 * MM, plan.totals.kerf)
        assertEquals(10 * MM, plan.totals.trim)
        assertEquals(26_250_000L, plan.totals.scrap)
        val malformed = PartImport.parts(
            "label;length;quantity\nA;1.250,5;1\nB;1.250;1",
            UnitKind.MM,
            ';',
            decimalSeparator = ','
        )
        assertTrue(malformed.rows.isEmpty())
        assertEquals(2, malformed.errors.size)
    }

    @Test fun invalidRowsRemainVisibleAndValidRowsArePreserved() {
        val p = PartImport.parts("label,length,quantity\nA,0,0\nB,10,2\nC,2", UnitKind.MM)
        assertEquals(listOf("B"), p.rows.map { it.label })
        assertEquals(3, p.errors.size)
        assertTrue(p.errors.any { "Row 2: invalid length" == it })
        assertTrue(p.errors.any { "Row 2: invalid quantity" == it })
        assertTrue(p.errors.any { it.startsWith("Row 4:") })
    }

    @Test fun rejectsInvalidMappingAndLimits() {
        val text = "label,length,quantity\nA,3,500\nB,4,1"
        assertTrue(PartImport.parts(text, UnitKind.MM).errors.isNotEmpty())
        assertTrue(PartImport.parts(text, UnitKind.MM, mapping = PartImport.Mapping(0, 0, 2)).errors.isNotEmpty())
        assertTrue(PartImport.parts(text, UnitKind.MM, mapping = PartImport.Mapping(0, 5, 2)).errors.isNotEmpty())
        assertFails { PartImport.records("a,\"b", ',') }
        assertFails { PartImport.records("a,".repeat(101), ',') }
        assertFails { PartImport.records("x".repeat(1024 * 1024 + 1), ',') }
    }

    @Test fun emptyDraftIsStructurallyValidButNotSolvable() {
        val p =
            Project(
                "p",
                "Empty",
                UnitKind.MM,
                null,
                0,
                listOf(Group("g", "Material", 0, 0, 0, 0, emptyList(), emptyList()))
            )
        assertNull(InputValidator.structuralError(p))
        assertNotNull(InputValidator.error(p, Mode.AVAILABLE, Objective.PURCHASE_LENGTH))
        val duplicate = p.copy(groups = listOf(p.groups.single().copy(parts = listOf(PartRow("g", "", MM, 1)))))
        assertNotNull(InputValidator.structuralError(duplicate))
    }
}
