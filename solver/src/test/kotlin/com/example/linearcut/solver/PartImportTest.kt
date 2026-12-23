package com.example.linearcut.solver

import kotlin.test.*

class PartImportTest {
    @Test fun mapsReorderedColumnsAndPreservesDuplicates() {
        val input = "\uFEFFQty,Ignore,Name,Size\r\n2,x,\"A, B\",200.5\r\n2,y,\"A, B\",200.5"
        val p = PartImport.parts(input, UnitKind.MM, mapping = PartImport.Mapping(2,3,0))
        assertTrue(p.errors.isEmpty(), p.errors.toString())
        assertEquals(listOf(2,2),p.rows.map { it.quantity })
        assertEquals(listOf(200_500_000L,200_500_000L),p.rows.map { it.length })
        assertEquals(listOf("A, B","A, B"),p.rows.map { it.label })
        assertNotEquals(p.rows[0].id,p.rows[1].id)
    }
    @Test fun headerlessTsvOptionalLabelAndExactInches() {
        val p = PartImport.parts("1 1/8\t3\n2\t1",UnitKind.INCH,'\t',PartImport.Mapping(null,0,1),false)
        assertTrue(p.errors.isEmpty())
        assertEquals(28_575_000L,p.rows.first().length)
        assertEquals("",p.rows.first().label)
    }
    @Test fun invalidRowsRemainVisibleAndValidRowsArePreserved() {
        val p = PartImport.parts("label,length,quantity\nA,0,0\nB,10,2\nC,2",UnitKind.MM)
        assertEquals(listOf("B"),p.rows.map { it.label })
        assertEquals(3,p.errors.size)
        assertTrue(p.errors.any { "Row 2: invalid length"==it })
        assertTrue(p.errors.any { "Row 2: invalid quantity"==it })
        assertTrue(p.errors.any { it.startsWith("Row 4:") })
    }
    @Test fun rejectsInvalidMappingAndLimits() {
        val text = "label,length,quantity\nA,3,500\nB,4,1"
        assertTrue(PartImport.parts(text,UnitKind.MM).errors.isNotEmpty())
        assertTrue(PartImport.parts(text,UnitKind.MM,mapping=PartImport.Mapping(0,0,2)).errors.isNotEmpty())
        assertTrue(PartImport.parts(text,UnitKind.MM,mapping=PartImport.Mapping(0,5,2)).errors.isNotEmpty())
        assertFails { PartImport.records("a,\"b",',') }
        assertFails { PartImport.records("a,".repeat(101),',') }
        assertFails { PartImport.records("x".repeat(1024*1024+1),',') }
    }
    @Test fun emptyDraftIsStructurallyValidButNotSolvable() {
        val p = Project("p","Empty",UnitKind.MM,null,0,listOf(Group("g","Material",0,0,0,0,emptyList(),emptyList())))
        assertNull(InputValidator.structuralError(p))
        assertNotNull(InputValidator.error(p,Mode.AVAILABLE,Objective.PURCHASE_LENGTH))
        val duplicate=p.copy(groups=listOf(p.groups.single().copy(parts=listOf(PartRow("g","",MM,1)))))
        assertNotNull(InputValidator.structuralError(duplicate))
    }
}
