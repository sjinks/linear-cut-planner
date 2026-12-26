package com.example.linearcut

import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Solver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageTest {
    @Test fun emptyAndPopulatedSnapshotsRoundTripWithoutTrustedPlan() {
        for (p in listOf(newProject(false), newProject(true))) {
            val json = ProjectJson.encode(p)
            assertEquals(p, ProjectJson.decode(json))
            val restored = ProjectJson.decode(json, true)
            assertNotEquals(p.id, restored.id)
            assertEquals(p.groups, restored.groups)
            assertEquals(0L, restored.revision)
        }
    }

    @Test fun malformedSchemaInvalidLengthAndDuplicateIdentityRejected() {
        val p = newProject(true)
        val json = ProjectJson.encode(p)
        assertTrue(runCatching { ProjectJson.decode(json.replace("\"schema\":1", "\"schema\":2"), true) }.isFailure)
        val g = p.groups.single()
        for (bad in listOf(
            g.copy(parts = listOf(g.parts.first().copy(length = 0))),
            g.copy(parts = listOf(g.parts.first().copy(id = g.id))),
            g.copy(parts = listOf(g.parts.first().copy(quantity = 501)))
        )) {
            assertTrue(
                runCatching {
                    ProjectJson.decode(ProjectJson.encode(p.copy(groups = listOf(bad))), true)
                }.isFailure
            )
        }
    }

    @Test fun formulaLikeLabelsAreEscapedAndExactLengthsUnmodified() {
        val original = newProject(true)
        val g = original.groups.single()
        val p = original.copy(
            groups = listOf(
                g.copy(
                    parts = g.parts.mapIndexed { i, row ->
                        row.copy(label = listOf(" =1+1", "\tcmd", "A,\"B\"")[i])
                    }
                )
            )
        )
        val plan = Solver.solve(p, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan!!
        val csv = Csv.plan(p, plan)
        assertTrue(csv.contains("\"' =1+1\""))
        assertTrue(csv.contains("\"'\tcmd\""))
        assertTrue(csv.contains("\"A,\"\"B\"\"\""))
        assertTrue(csv.contains("2400000000"))
        assertTrue(runCatching { Csv.plan(p.copy(revision = 1), plan) }.isFailure)
    }
}
