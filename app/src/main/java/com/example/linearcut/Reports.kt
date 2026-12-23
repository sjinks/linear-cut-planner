package com.example.linearcut

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.linearcut.solver.*
import java.io.OutputStream

internal object Reports {
    fun summary(context:Context,p: Project, plan: Plan): List<String> = buildList {
        val t=plan.totals
        val sep=java.text.DecimalFormatSymbols.getInstance(context.resources.configuration.locales[0]).decimalSeparator
        fun mm(value:Long)=Lengths.exactMm(value).replace('.',sep)+" "+context.getString(R.string.ui_mm)
        fun money(value:Long)=p.currency?.let{Money.display(value,it).replace('.',sep)+" "+it}
            ?: context.getString(R.string.report_minor_units,value)
        fun mode()=context.getString(if(plan.mode==Mode.AVAILABLE) R.string.ui_mode_available else R.string.ui_mode_purchase)
        fun objective()=context.getString(if(plan.objective==Objective.PURCHASE_LENGTH) R.string.ui_purchase_length else R.string.ui_purchase_cost)
        val unknown=context.getString(R.string.ui_unknown)
        add(p.name)
        add(context.getString(R.string.report_generated,java.time.Instant.now().toString()))
        add(context.getString(R.string.report_revision,plan.revision,mode(),objective()))
        add(context.getString(if(plan.outcome==Outcome.OPTIMAL) R.string.ui_proven_optimal else R.string.ui_best_plan_found))
        add(context.getString(R.string.ui_gross_stock,mm(t.gross)))
        if(t.gross>0) add(context.getString(R.string.ui_yield,t.finished.toBigDecimal().multiply(100.toBigDecimal()).divide(t.gross.toBigDecimal(),2,java.math.RoundingMode.HALF_UP).toPlainString().replace('.',sep)))
        add(context.getString(R.string.ui_purchase_summary,mm(t.purchased),t.cost?.let(::money) ?: unknown))
        add(context.getString(R.string.report_parts,mm(t.finished),mm(t.kerf),mm(t.trim)))
        add(context.getString(R.string.report_remainders,mm(t.reusable),mm(t.scrap)))
        add(context.getString(R.string.report_purchase_list))
        for((g,gp) in p.groups.zip(plan.groups)) {
            add(g.label)
            for((stockId,bars) in gp.bars.groupBy { it.stockId }) {
                val stock=g.stock.first { it.id==stockId }
                val origin=context.getString(if(stock.origin==Origin.PURCHASE) R.string.ui_origin_purchase else R.string.ui_origin_existing)
                val price=if(stock.origin==Origin.PURCHASE) " "+context.getString(R.string.report_price_bar,stock.price?.let(::money) ?: unknown) else ""
                add(context.getString(R.string.ui_stock_summary,origin,bars.size,mm(stock.length),stock.label)+price)
            }
            add(context.getString(R.string.report_group_settings,mm(g.kerf),mm(g.startTrim),mm(g.endTrim)))
            for(b in gp.bars) {
                val stock=g.stock.first { it.id==b.stockId }
                add(context.getString(R.string.ui_bar_summary,stock.label,b.ordinal,mm(stock.length)))
                for((i,piece) in b.pieces.withIndex()) {
                    val r=g.parts.first { it.id==piece.rowId }
                    add("  ${i+1}. ${r.label} #${piece.ordinal}: ${mm(r.length)}")
                }
                val tail=context.getString(when(b.tail) { Tail.NONE->R.string.ui_tail_none; Tail.REUSABLE->R.string.ui_tail_reusable; Tail.SCRAP->R.string.ui_tail_scrap })
                add("  "+context.getString(R.string.report_bar_loss,mm(b.kerf),mm(b.trim),mm(b.remainder),tail))
            }
        }
        add(context.getString(R.string.report_verify))
    }
    fun pdf(context:Context,p: Project,plan: Plan,out: OutputStream,letter: Boolean) {
        require(plan.outcome in listOf(Outcome.OPTIMAL,Outcome.COMPLETE_BEST_FOUND) && PlanValidator.validate(p,plan)==null)
        val width=if(letter)612 else 595;val height=if(letter)792 else 842
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=11f;typeface=Typeface.MONOSPACE }
        val margin=40f;val lines=mutableListOf<String>()
        for(line in summary(context,p,plan).flatMap { it.lines() }) {
            var rest=line.map { if(it.isISOControl()) ' ' else it }.joinToString("")
            do {
                val count=paint.breakText(rest,true,width-2*margin,null).coerceAtLeast(1)
                val split=if(count<rest.length && count>1 && Character.isHighSurrogate(rest[count-1])) count-1 else count
                lines.add(rest.take(split));rest=rest.drop(split)
            } while(rest.isNotEmpty())
        }
        val document = PdfDocument()
        try {
            val pageLines=((height-100)/15).coerceAtLeast(1)
            val pages=lines.chunked(pageLines)
            for((index,content) in pages.withIndex()) {
                val page=document.startPage(PdfDocument.PageInfo.Builder(width,height,index+1).create())
                content.forEachIndexed { i,t -> page.canvas.drawText(t,margin,margin+i*15,paint) }
                page.canvas.drawText(context.getString(R.string.report_page,index+1,pages.size),margin,height-30f,paint)
                document.finishPage(page)
            }
            document.writeTo(out)
        } finally { document.close() }
    }
}
