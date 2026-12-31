@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Money
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.StockRow
import java.text.DecimalFormatSymbols

private const val MAX_STOCK_ROWS = 200
private const val MAX_STOCK_QUANTITY = 500
private const val MAX_STOCK_LABEL_LENGTH = 100
private const val DEFAULT_STOCK_LENGTH = 6000 * MM

internal fun LazyListScope.stockSection(model: PlannerModel, project: Project, group: Group, state: EditorState) {
    item("stock-header") {
        SectionHeading(stringResource(R.string.ui_stock), stringResource(R.string.ui_stock_subtitle))
        if (group.stock.isEmpty()) {
            Text(stringResource(R.string.ui_no_stock), style = MaterialTheme.typography.bodyMedium)
        }
    }
    val canAdd = project.groups.sumOf { it.stock.size } < MAX_STOCK_ROWS
    item("stock-actions-" + group.id) {
        FlowRow {
            TextButton(enabled = canAdd, onClick = {
                model.group(group.id) {
                    it.copy(stock = it.stock + StockRow(id(), "", DEFAULT_STOCK_LENGTH, Origin.EXISTING, 1))
                }
            }) { Text(stringResource(R.string.ui_add_existing)) }
            TextButton(enabled = canAdd, onClick = {
                model.group(group.id) {
                    it.copy(stock = it.stock + StockRow(id(), "", DEFAULT_STOCK_LENGTH, Origin.PURCHASE, null))
                }
            }) { Text(stringResource(R.string.ui_add_purchase)) }
        }
    }
    items(group.stock, key = { row -> "stock-" + row.id }) { row ->
        key(group.id, project.unit) { StockCard(model, project, group, state, row) }
    }
}

@Composable
private fun StockCard(model: PlannerModel, project: Project, group: Group, state: EditorState, row: StockRow) {
    OutlinedCard(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(CardInset), verticalArrangement = Arrangement.spacedBy(ActionGap)) {
            val groupIndex = project.groups.indexOfFirst { it.id == group.id }
            Text("${Reports.stockReference(groupIndex, group, row)} ${row.origin.label()}")
            Field(model, row.id + "label", row.label, stringResource(R.string.ui_stock_label), {
                it.codePointCount(0, it.length) <= MAX_STOCK_LABEL_LENGTH
            }) { value ->
                model.updateStock(group.id, row.id) { it.copy(label = value) }
            }
            Dimension(
                model,
                row.id + "length",
                row.length,
                project.unit,
                stringResource(R.string.ui_stock_length),
                false
            ) { value ->
                model.updateStock(group.id, row.id) { it.copy(length = value) }
            }
            StockQuantityField(model, group, row)
            if (row.origin == Origin.PURCHASE && project.currency != null && "currency" !in state.invalid) {
                StockPriceField(model, group, row, requireNotNull(project.currency))
            }
            TextButton(onClick = {
                model.group(group.id) { it.copy(stock = it.stock.filterNot { candidate -> candidate.id == row.id }) }
            }) { Text(stringResource(R.string.ui_remove_stock)) }
        }
    }
}

@Composable
private fun StockQuantityField(model: PlannerModel, group: Group, row: StockRow) {
    val purchase = row.origin == Origin.PURCHASE
    Field(
        model,
        row.id + "qty",
        row.quantity?.toString() ?: "",
        stringResource(if (purchase) R.string.ui_stock_maximum else R.string.ui_available_count),
        { raw -> (purchase && raw.isEmpty()) || raw.toIntOrNull()?.let { it in 1..MAX_STOCK_QUANTITY } == true }
    ) { value ->
        model.updateStock(group.id, row.id) { it.copy(quantity = value.toIntOrNull()) }
    }
}

@Composable
private fun StockPriceField(model: PlannerModel, group: Group, row: StockRow, currency: String) {
    val separator = DecimalFormatSymbols.getInstance().decimalSeparator
    Field(
        model,
        row.id + "price",
        row.price?.let { Money.display(it, currency).replace('.', separator) } ?: "",
        stringResource(R.string.ui_bar_price, currency),
        { it.isEmpty() || runCatching { Money.parse(it, currency, separator) }.isSuccess }
    ) { value ->
        model.updateStock(group.id, row.id) {
            it.copy(price = value.takeIf(String::isNotEmpty)?.let { raw -> Money.parse(raw, currency, separator) })
        }
    }
}

private fun PlannerModel.updateStock(groupId: String, rowId: String, change: (StockRow) -> StockRow) {
    group(groupId) { group ->
        group.copy(stock = group.stock.map { if (it.id == rowId) change(it) else it })
    }
}
