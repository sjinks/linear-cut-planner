package com.example.linearcut

import com.example.linearcut.solver.InputValidator
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Outcome
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.PlanValidator
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.Result

/** Main-thread request identity, including repeated calculations of unchanged input. */
internal class CalculationEpoch {
    private var generation = 0L
    fun invalidate() {
        generation++
    }
    fun ticket() = generation
    fun current(ticket: Long) = ticket == generation
}

internal fun canExport(
    current: Project?,
    snapshot: Project?,
    invalid: Boolean,
    objective: Objective,
    published: List<Result>,
    kind: String,
    plan: Plan?
): Boolean {
    if (current == null || snapshot == null || current != snapshot || invalid) return false
    return when (kind) {
        "backup" -> plan == null && InputValidator.structuralError(snapshot) == null

        "csv", "pdf" ->
            plan != null &&
                plan.outcome in setOf(Outcome.OPTIMAL, Outcome.COMPLETE_BEST_FOUND) &&
                plan.objective == objective && published.any { it.plan == plan } &&
                PlanValidator.validate(snapshot, plan) == null

        else -> false
    }
}
