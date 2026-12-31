package com.example.linearcut

import android.content.Context
import com.example.linearcut.solver.Bar
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.Lengths
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Money
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Outcome
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.PlanValidator
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.StockRow
import com.example.linearcut.solver.Tail
import java.io.OutputStream

internal object Reports {
    // Report-local reference derived from the original group and stock row order,
    // not the filtered allocation order. Unique even for duplicate/blank labels.
    fun stockReference(groupIndex: Int, group: Group, stock: StockRow): String {
        val rowIndex = group.stock.indexOfFirst { it.id == stock.id }
        require(rowIndex >= 0)
        return "[${groupIndex + 1}.${rowIndex + 1}]"
    }

    private fun origin(context: Context, stock: StockRow) = context.getString(
        if (stock.origin == Origin.PURCHASE) R.string.ui_origin_purchase else R.string.ui_origin_existing
    )

    private fun labelSuffix(stock: StockRow) = if (stock.label.isBlank()) "" else " — ${stock.label}"

    fun stockSummary(
        context: Context,
        groupIndex: Int,
        group: Group,
        stock: StockRow,
        count: Int,
        length: String
    ): String = context.getString(
        R.string.ui_stock_summary,
        stockReference(groupIndex, group, stock),
        origin(context, stock),
        count,
        length
    ) +
        labelSuffix(stock)

    fun barSummary(
        context: Context,
        groupIndex: Int,
        group: Group,
        stock: StockRow,
        ordinal: Int,
        length: String
    ): String = context.getString(
        R.string.ui_bar_summary,
        stockReference(groupIndex, group, stock),
        ordinal,
        origin(context, stock),
        length
    ) +
        labelSuffix(stock)

    fun summary(context: Context, p: Project, plan: Plan): List<String> =
        blocks(context, p, plan).flatMap { listOfNotNull(it.heading) + it.lines }

    private fun blocks(context: Context, p: Project, plan: Plan): List<ReportBlock> = buildList {
        fun addLine(line: String) {
            add(ReportBlock(listOf(line)))
        }
        val t = plan.totals
        val sep = java.text.DecimalFormatSymbols.getInstance(
            context.resources.configuration.locales[0]
        ).decimalSeparator
        fun mm(value: Long) = Lengths.exactMm(value).replace('.', sep) + " " + context.getString(R.string.ui_mm)
        fun money(value: Long) = p.currency?.let { Money.display(value, it).replace('.', sep) + " " + it }
            ?: context.getString(R.string.report_minor_units, value)
        fun mode() = context.getString(
            if (plan.mode ==
                Mode.AVAILABLE
            ) {
                R.string.ui_mode_available
            } else {
                R.string.ui_mode_purchase
            }
        )
        fun objective() = context.getString(
            if (plan.objective ==
                Objective.PURCHASE_LENGTH
            ) {
                R.string.ui_purchase_length
            } else {
                R.string.ui_purchase_cost
            }
        )
        val unknown = context.getString(R.string.ui_unknown)
        addLine(p.name)
        addLine(context.getString(R.string.report_generated, java.time.Instant.now().toString()))
        addLine(context.getString(R.string.report_revision, plan.revision, mode(), objective()))
        addLine(
            context.getString(
                if (plan.outcome ==
                    Outcome.OPTIMAL
                ) {
                    R.string.ui_proven_optimal
                } else {
                    R.string.ui_best_plan_found
                }
            )
        )
        addLine(context.getString(R.string.ui_gross_stock, mm(t.gross)))
        if (t.gross >
            0
        ) {
            addLine(
                context.getString(
                    R.string.ui_yield,
                    t.finished.toBigDecimal().multiply(
                        100.toBigDecimal()
                    ).divide(
                        t.gross.toBigDecimal(),
                        2,
                        java.math.RoundingMode.HALF_UP
                    ).toPlainString().replace('.', sep)
                )
            )
        }
        addLine(context.getString(R.string.ui_purchase_summary, mm(t.purchased), t.cost?.let(::money) ?: unknown))
        addLine(context.getString(R.string.report_parts, mm(t.finished), mm(t.kerf), mm(t.trim)))
        addLine(context.getString(R.string.report_remainders, mm(t.reusable), mm(t.scrap)))
        addLine(context.getString(R.string.report_purchase_list))
        addAll(groupBlocks(context, p, plan, ::mm, ::money, unknown))
        addLine(context.getString(R.string.report_verify))
    }

    internal fun pages(context: Context, p: Project, plan: Plan, letter: Boolean): List<List<String>> =
        ReportPdf.pages(blocks(context, p, plan), letter)

    fun pdf(context: Context, p: Project, plan: Plan, out: OutputStream, letter: Boolean) {
        require(
            plan.outcome in listOf(Outcome.OPTIMAL, Outcome.COMPLETE_BEST_FOUND) &&
                PlanValidator.validate(p, plan) == null
        )
        ReportPdf.write(context, blocks(context, p, plan), out, letter)
    }
}

private fun groupBlocks(
    context: Context,
    p: Project,
    plan: Plan,
    mm: (Long) -> String,
    money: (Long) -> String,
    unknown: String
): List<ReportBlock> = buildList {
    fun addLine(line: String) {
        add(ReportBlock(listOf(line)))
    }
    for ((groupIndex, pair) in p.groups.zip(plan.groups).withIndex()) {
        val (g, gp) = pair
        addLine(g.label)
        for ((stockId, bars) in gp.bars.groupBy { it.stockId }) {
            val stock = g.stock.first { it.id == stockId }
            val price = if (stock.origin ==
                Origin.PURCHASE
            ) {
                " " +
                    context.getString(R.string.report_price_bar, stock.price?.let(money) ?: unknown).trimStart()
            } else {
                ""
            }
            addLine(Reports.stockSummary(context, groupIndex, g, stock, bars.size, mm(stock.length)) + price)
        }
        addLine(context.getString(R.string.report_group_settings, mm(g.kerf), mm(g.startTrim), mm(g.endTrim)))
        for (bar in gp.bars) {
            add(barBlock(context, groupIndex, g, bar, mm))
        }
    }
}

private fun barBlock(context: Context, groupIndex: Int, group: Group, bar: Bar, mm: (Long) -> String): ReportBlock {
    val stock = group.stock.first { it.id == bar.stockId }
    val heading = Reports.barSummary(context, groupIndex, group, stock, bar.ordinal, mm(stock.length))
    val lines = buildList {
        for ((index, piece) in bar.pieces.withIndex()) {
            val row = group.parts.first { it.id == piece.rowId }
            add("  ${index + 1}. ${row.label} #${piece.ordinal}: ${mm(row.length)}")
        }
        val tail = context.getString(
            when (bar.tail) {
                Tail.NONE -> R.string.ui_tail_none
                Tail.REUSABLE -> R.string.ui_tail_reusable
                Tail.SCRAP -> R.string.ui_tail_scrap
            }
        )
        add("  " + context.getString(R.string.report_bar_loss, mm(bar.kerf), mm(bar.trim), mm(bar.remainder), tail))
    }
    return ReportBlock(lines, heading)
}
