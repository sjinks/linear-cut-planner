@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.linearcut.solver.Bar
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.Lengths
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Money
import com.example.linearcut.solver.Outcome
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.StockRow
import java.text.DecimalFormatSymbols

internal fun LazyListScope.resultsSection(
    s: EditorState,
    p: Project,
    selected: Int,
    unitLabel: String,
    onSelected: (Int) -> Unit,
    onPreview: (Plan) -> Unit,
    onCsv: (Plan) -> Unit
) {
    if (s.results.isEmpty()) {
        item("empty-results") {
            SectionHeading(
                stringResource(R.string.ui_results),
                stringResource(if (s.running) R.string.ui_calculating else R.string.ui_no_results)
            )
            if (s.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    }
    if (s.results.isEmpty()) return
    resultSelector(s, selected, onSelected)
    val result = s.results[selected.coerceIn(0, s.results.lastIndex)]
    val plan = result.plan
    if (plan == null) {
        item("result-error") { Text(result.error ?: result.outcome.label()) }
        return
    }
    val decimal = DecimalFormatSymbols.getInstance().decimalSeparator
    fun dim(value: Long): String {
        val shown = Lengths.display(value, p.unit).replace('.', decimal)
        return shown + " " + unitLabel + (
            if (shown.startsWith(
                    "≈"
                )
            ) {
                " (${Lengths.exactMm(value)} mm)"
            } else {
                ""
            }
            )
    }
    resultSummary(s, p, plan, ::dim, onPreview, onCsv)
    resultGroups(p, plan, ::dim)
}
private fun LazyListScope.resultSelector(s: EditorState, selected: Int, onSelected: (Int) -> Unit) {
    item("result-selector") {
        SectionHeading(stringResource(R.string.ui_results))
        if (s.results.size >
            1
        ) {
            FlowRow(
                Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for ((i, result) in s.results.withIndex()) {
                    ChoiceChip(selected = selected == i, onClick = { onSelected(i) }, label = {
                        Text(
                            stringResource(
                                R.string.ui_mode_status,
                                (
                                    result.plan?.mode
                                        ?: if (i == 0) Mode.AVAILABLE else Mode.PURCHASE_ONLY
                                    ).label(),
                                result.outcome.label()
                            )
                        )
                    })
                }
            }
        }
    }
}

private fun LazyListScope.resultSummary(
    s: EditorState,
    p: Project,
    plan: Plan,
    dim: (Long) -> String,
    onPreview: (Plan) -> Unit,
    onCsv: (Plan) -> Unit
) {
    val complete = plan.outcome in listOf(Outcome.OPTIMAL, Outcome.COMPLETE_BEST_FOUND)
    item("result-summary") {
        SectionCard(plan.outcome.label()) {
            val total = plan.totals
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(total.count.toString(), stringResource(R.string.ui_bars_used))
                MetricTile(dim(total.scrap), stringResource(R.string.ui_scrap), accent = true)
            }
            val price =
                total.cost?.let { cost ->
                    p.currency?.let { currency ->
                        Money.display(cost, currency) + " " + currency
                    }
                        ?: "$cost minor units"
                }
                    ?: stringResource(R.string.ui_unknown)
            Text(stringResource(R.string.ui_purchase_summary, dim(total.purchased), price))
            if (s.results.size == 2 &&
                s.results.all {
                    it.outcome in
                        setOf(Outcome.OPTIMAL, Outcome.COMPLETE_BEST_FOUND)
                }
            ) {
                val a = s.results[0].plan!!.totals
                val b = s.results[1].plan!!.totals
                Text(
                    stringResource(
                        R.string.ui_purchase_compare,
                        dim(a.purchased),
                        dim(b.purchased)
                    )
                )
                if (a.cost != null && b.cost != null &&
                    p.currency != null
                ) {
                    Text(
                        stringResource(
                            R.string.ui_cost_compare,
                            Money.display(a.cost!!, p.currency!!),
                            Money.display(b.cost!!, p.currency!!),
                            p.currency!!
                        )
                    )
                }
            }
            Text(
                stringResource(
                    R.string.ui_finished_summary,
                    dim(total.finished),
                    pluralStringResource(R.plurals.ui_count_bars, total.count, total.count)
                )
            )
            Text(stringResource(R.string.ui_gross_stock, dim(total.gross)))
            if (total.gross >
                0
            ) {
                Text(
                    stringResource(
                        R.string.ui_yield,
                        total.finished.toBigDecimal().multiply(
                            100.toBigDecimal()
                        ).divide(
                            total.gross.toBigDecimal(),
                            2,
                            java.math.RoundingMode.HALF_UP
                        ).toPlainString()
                    )
                )
            }
            Text(
                stringResource(
                    R.string.ui_loss_summary,
                    dim(total.kerf),
                    dim(total.trim),
                    dim(total.reusable),
                    dim(total.scrap)
                )
            )
            ResponsiveActions { actionModifier ->
                Button(enabled = complete, onClick = {
                    onPreview(plan)
                }, modifier = actionModifier) { Text(stringResource(R.string.ui_pdf_preview)) }
                OutlinedButton(enabled = complete, onClick = {
                    onCsv(plan)
                }, modifier = actionModifier) { Text(stringResource(R.string.ui_csv_export)) }
            }
        }
    }
}

private fun LazyListScope.resultGroups(p: Project, plan: Plan, dim: (Long) -> String) {
    for ((groupIndex, pair) in p.groups.zip(plan.groups).withIndex()) {
        val (mg, gp) = pair
        item("result-group-" + mg.id) {
            val context = androidx.compose.ui.platform.LocalContext.current
            Text(mg.label, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.ui_unassigned_count, gp.unassigned.size))
            for ((stockId, bars) in gp.bars.groupBy { it.stockId }) {
                val stock = mg.stock.first { it.id == stockId }
                Text(
                    Reports.stockSummary(
                        context,
                        groupIndex,
                        mg,
                        stock,
                        bars.size,
                        dim(stock.length)
                    )
                )
            }
            if (gp.unassigned.isNotEmpty()) {
                Text(
                    gp.unassigned.joinToString(" · ") { pc ->
                        val row = mg.parts.first {
                            it.id ==
                                pc.rowId
                        }
                        "${row.label} #${pc.ordinal}: ${dim(row.length)}"
                    }
                )
            }
        }
        items(gp.bars, key = { b ->
            "bar-" + mg.id.length + ":" + mg.id + b.stockId.length + ":" + b.stockId + ":" +
                b.ordinal
        }) { b ->
            val context = androidx.compose.ui.platform.LocalContext.current
            val stock = mg.stock.first { it.id == b.stockId }
            SectionCard(
                Reports.barSummary(context, groupIndex, mg, stock, b.ordinal, dim(stock.length))
            ) {
                CutDiagram(mg, b, stock)
                Text(
                    b.pieces.joinToString(" · ") { pc ->
                        val r = mg.parts.first { it.id == pc.rowId }
                        "${r.label} #${pc.ordinal}: ${dim(r.length)}"
                    }
                )
                Text(
                    stringResource(
                        R.string.ui_bar_loss,
                        Lengths.exactMm(b.kerf),
                        Lengths.exactMm(b.trim),
                        Lengths.exactMm(b.remainder),
                        b.tail.label()
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable private fun MetricTile(value: String, label: String, accent: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (accent) colors.tertiaryContainer else colors.primaryContainer,
        contentColor = if (accent) colors.onTertiaryContainer else colors.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(Modifier.widthIn(min = 112.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable private fun CutDiagram(g: Group, b: Bar, s: StockRow) {
    val part = MaterialTheme.colorScheme.primary
    val tail = MaterialTheme.colorScheme.tertiary
    val description = stringResource(R.string.ui_cut_diagram_description)
    Canvas(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = description }) {
        var x = 0f
        fun draw(l: Long, c: Color) {
            val w = (l.toDouble() / s.length * size.width).toFloat()
            drawRect(c, Offset(x, 0f), Size(w, size.height))
            x +=
                w
        }
        draw(g.startTrim, Color.Gray)
        for (pc in b.pieces) {
            draw(g.parts.first { it.id == pc.rowId }.length, part)
            draw(
                if (b.kerf ==
                    0L
                ) {
                    0
                } else {
                    g.kerf
                },
                Color.Black
            )
        }
        draw(g.endTrim, Color.Gray)
        draw(b.remainder, tail)
    }
}
