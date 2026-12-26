package com.example.linearcut

import com.example.linearcut.solver.Group
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.Solver
import com.example.linearcut.solver.StockRow
import com.example.linearcut.solver.UnitKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessTest {
    private val p = Project(
        "p",
        "Sample",
        UnitKind.MM,
        "USD",
        0,
        listOf(
            Group(
                "g",
                "Steel",
                3 * MM,
                0,
                0,
                300 * MM,
                listOf(PartRow("part", "A", 2400 * MM, 1)),
                listOf(StockRow("stock", "6 m bar", 6000 * MM, Origin.PURCHASE, null, 1000))
            )
        )
    )

    @Test fun lateResultFromCancelledCalculationCannotBePublished() {
        val epoch = CalculationEpoch()
        val first = epoch.ticket()
        epoch.invalidate() // edit, cancellation, or recalculation with exactly the same input
        val next = epoch.ticket()
        assertFalse(epoch.current(first))
        assertTrue(epoch.current(next))
        epoch.invalidate()
        assertFalse(epoch.current(next))
    }

    @Test fun onlyCurrentCompletePublishedPlanCanBeExported() {
        val result = Solver.solve(p, Mode.AVAILABLE, Objective.PURCHASE_LENGTH)
        val plan = result.plan!!
        assertTrue(canExport(p, p, false, Objective.PURCHASE_LENGTH, listOf(result), "pdf", plan))
        assertFalse(canExport(p.copy(revision = 1), p, false, Objective.PURCHASE_LENGTH, listOf(result), "pdf", plan))
        assertFalse(
            canExport(
                p.copy(name = "Changed without revision"),
                p,
                false,
                Objective.PURCHASE_LENGTH,
                listOf(result),
                "csv",
                plan
            )
        )
        assertFalse(canExport(p, p, true, Objective.PURCHASE_LENGTH, listOf(result), "pdf", plan))
        assertFalse(canExport(p, p, false, Objective.PURCHASE_COST, listOf(result), "pdf", plan))
        assertFalse(canExport(p, p, false, Objective.PURCHASE_LENGTH, emptyList(), "pdf", plan))
        assertFalse(canExport(p, p, false, Objective.PURCHASE_LENGTH, listOf(result), "csv", null))
        assertTrue(canExport(p, p, false, Objective.PURCHASE_LENGTH, emptyList(), "backup", null))
    }
}
