package com.example.linearcut

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Outcome
import com.example.linearcut.solver.Tail
import com.example.linearcut.solver.UnitKind

@Composable internal fun UnitKind.label() = stringResource(
    if (this ==
        UnitKind.MM
    ) {
        R.string.ui_mm
    } else {
        R.string.ui_inch
    }
)

@Composable internal fun Origin.label() = stringResource(
    if (this ==
        Origin.EXISTING
    ) {
        R.string.ui_origin_existing
    } else {
        R.string.ui_origin_purchase
    }
)

@Composable internal fun Mode.label() = stringResource(
    if (this ==
        Mode.AVAILABLE
    ) {
        R.string.ui_mode_available
    } else {
        R.string.ui_mode_purchase
    }
)

@Composable internal fun Objective.label() = stringResource(
    if (this ==
        Objective.PURCHASE_LENGTH
    ) {
        R.string.ui_purchase_length
    } else {
        R.string.ui_purchase_cost
    }
)

@Composable internal fun Tail.label() = stringResource(
    when (this) {
        Tail.NONE -> R.string.ui_tail_none
        Tail.REUSABLE -> R.string.ui_tail_reusable
        Tail.SCRAP -> R.string.ui_tail_scrap
    }
)

@Composable internal fun Outcome.label() = stringResource(
    when (this) {
        Outcome.OPTIMAL -> R.string.ui_proven_optimal
        Outcome.COMPLETE_BEST_FOUND -> R.string.ui_best_plan_found
        Outcome.INFEASIBLE_PROVEN -> R.string.ui_infeasible
        Outcome.SEARCH_INCOMPLETE -> R.string.ui_search_incomplete
        Outcome.CANCELLED -> R.string.ui_status_cancelled
        Outcome.INVALID_INPUT -> R.string.ui_status_invalid_input
        Outcome.INTERNAL_ERROR -> R.string.ui_status_internal_error
    }
)
