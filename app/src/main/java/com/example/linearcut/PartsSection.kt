@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.Project

private const val MAX_PIECES = 500
private const val MAX_LABEL_LENGTH = 100
private const val DEFAULT_PART_LENGTH = 1000 * MM

internal fun LazyListScope.partsSection(model: PlannerModel, project: Project, group: Group, onImport: () -> Unit) {
    val groupPieces = group.parts.sumOf { it.quantity }
    val projectPieces = project.groups.sumOf { it.parts.sumOf(PartRow::quantity) }
    item("parts-header") {
        SectionHeading(
            stringResource(R.string.ui_parts),
            pluralStringResource(R.plurals.ui_count_pieces, groupPieces, groupPieces)
        )
        if (group.parts.isEmpty()) {
            Text(stringResource(R.string.ui_no_parts), style = MaterialTheme.typography.bodyMedium)
        }
    }
    item("part-actions-" + group.id) {
        FlowRow {
            TextButton(
                enabled = projectPieces < MAX_PIECES,
                onClick = {
                    model.group(group.id) {
                        it.copy(parts = it.parts + PartRow(id(), "", DEFAULT_PART_LENGTH, 1))
                    }
                }
            ) { Text(stringResource(R.string.ui_add_part)) }
            TextButton(onClick = onImport) { Text(stringResource(R.string.ui_csv_paste)) }
        }
    }
    itemsIndexed(group.parts, key = { _, row -> "part-" + row.id }) { index, row ->
        key(group.id, project.unit) {
            PartCard(model, project, group, index, row)
        }
    }
}

@Composable
private fun PartCard(model: PlannerModel, project: Project, group: Group, index: Int, row: PartRow) {
    val projectPieces = project.groups.sumOf { it.parts.sumOf(PartRow::quantity) }
    OutlinedCard(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(CardInset), verticalArrangement = Arrangement.spacedBy(ActionGap)) {
            Text(stringResource(R.string.ui_part_row, index + 1), style = MaterialTheme.typography.titleMedium)
            Field(model, row.id + "label", row.label, stringResource(R.string.ui_part_label), {
                it.codePointCount(0, it.length) <= MAX_LABEL_LENGTH
            }) { value ->
                model.updatePart(group.id, row.id) { it.copy(label = value) }
            }
            Dimension(
                model,
                row.id + "length",
                row.length,
                project.unit,
                stringResource(R.string.ui_finished_length),
                false
            ) { value ->
                model.updatePart(group.id, row.id) { it.copy(length = value) }
            }
            Field(
                model,
                row.id + "quantity",
                row.quantity.toString(),
                stringResource(R.string.ui_quantity),
                { raw ->
                    raw.toIntOrNull()?.let { quantity ->
                        quantity in 1..MAX_PIECES && projectPieces - row.quantity + quantity <= MAX_PIECES
                    } == true
                }
            ) { value ->
                model.updatePart(group.id, row.id) { it.copy(quantity = value.toInt()) }
            }
            PartActions(model, group, index, row, projectPieces)
        }
    }
}

@Composable
private fun PartActions(model: PlannerModel, group: Group, index: Int, row: PartRow, projectPieces: Int) {
    FlowRow {
        TextButton(enabled = index > 0, onClick = {
            model.group(group.id) {
                it.copy(parts = it.parts.toMutableList().apply { add(index - 1, removeAt(index)) })
            }
        }) { Text(stringResource(R.string.ui_move_up)) }
        TextButton(enabled = index < group.parts.lastIndex, onClick = {
            model.group(group.id) {
                it.copy(parts = it.parts.toMutableList().apply { add(index + 1, removeAt(index)) })
            }
        }) { Text(stringResource(R.string.ui_move_down)) }
    }
    FlowRow {
        TextButton(
            enabled = projectPieces + row.quantity <= MAX_PIECES,
            onClick = { model.group(group.id) { it.copy(parts = it.parts + row.copy(id = id())) } }
        ) { Text(stringResource(R.string.ui_duplicate)) }
        TextButton(onClick = {
            model.group(group.id) { it.copy(parts = it.parts.filterNot { candidate -> candidate.id == row.id }) }
        }) { Text(stringResource(R.string.ui_remove)) }
    }
}

private fun PlannerModel.updatePart(groupId: String, rowId: String, change: (PartRow) -> PartRow) {
    group(groupId) { group ->
        group.copy(parts = group.parts.map { if (it.id == rowId) change(it) else it })
    }
}
