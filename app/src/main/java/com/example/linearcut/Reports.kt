package com.example.linearcut

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.linearcut.solver.*
import java.io.OutputStream

internal object Reports {
    fun summary(p: Project, plan: Plan): List<String> = buildList {
        val t=plan.totals
        add(p.name); add("Generated: ${java.time.Instant.now()} UTC"); add("Revision ${plan.revision} · ${plan.mode.name} · ${plan.objective.name}")
        add(if(plan.outcome==Outcome.OPTIMAL) "Proven optimal" else "Best plan found")
        add("Gross stock: ${Lengths.exactMm(t.gross)} mm")
        if(t.gross>0) add("Yield: ${t.finished.toBigDecimal().multiply(100.toBigDecimal()).divide(t.gross.toBigDecimal(),2,java.math.RoundingMode.HALF_UP)}%")
        add("Purchased: ${Lengths.exactMm(t.purchased)} mm")
        val cost=t.cost?.let{value->p.currency?.let{Money.display(value,it)+" "+it} ?: "$value minor units"} ?: "unknown"
        add("Purchase cost: $cost")
        add("Parts ${Lengths.exactMm(t.finished)} mm / kerf ${Lengths.exactMm(t.kerf)} mm / trim ${Lengths.exactMm(t.trim)} mm")
        add("Reusable ${Lengths.exactMm(t.reusable)} mm / scrap ${Lengths.exactMm(t.scrap)} mm")
        add("Purchase list")
        for((g,gp) in p.groups.zip(plan.groups)) {
            add(g.label)
            for((stockId,bars) in gp.bars.groupBy { it.stockId }) {
                val s=g.stock.first { it.id==stockId }
                val price=if(s.origin==Origin.PURCHASE) {
                    val amount=s.price?.let{value->p.currency?.let{Money.display(value,it)+" "+it}} ?: "unknown"
                    " ($amount per bar)"
                } else ""
                add("${s.origin}: ${bars.size} × ${Lengths.exactMm(s.length)} mm — ${s.label}$price")
            }
            add("Kerf ${Lengths.exactMm(g.kerf)} mm; trim ${Lengths.exactMm(g.startTrim)} + ${Lengths.exactMm(g.endTrim)} mm")
            for(b in gp.bars) {
                val s=g.stock.first { it.id==b.stockId }
                add("Bar ${s.label} #${b.ordinal}: ${Lengths.exactMm(s.length)} mm")
                for((i,piece) in b.pieces.withIndex()) {
                    val r=g.parts.first { it.id==piece.rowId }
                    add("  ${i+1}. ${r.label} #${piece.ordinal}: ${Lengths.exactMm(r.length)} mm")
                }
                add("  Kerf ${Lengths.exactMm(b.kerf)}, trim ${Lengths.exactMm(b.trim)}, tail ${Lengths.exactMm(b.remainder)} mm (${b.tail})")
            }
        }
        add("Verify blade width, trim, dimensions, workholding and suitability independently before cutting.")
    }
    fun pdf(p: Project,plan: Plan,out: OutputStream,letter: Boolean) {
        require(plan.outcome in listOf(Outcome.OPTIMAL,Outcome.COMPLETE_BEST_FOUND) && PlanValidator.validate(p,plan)==null)
        val width=if(letter)612 else 595;val height=if(letter)792 else 842
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=11f;typeface=Typeface.MONOSPACE }
        val margin=40f;val lines=mutableListOf<String>()
        for(line in summary(p,plan).flatMap { it.lines() }) {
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
                page.canvas.drawText("Page ${index+1} / ${pages.size}",margin,height-30f,paint)
                document.finishPage(page)
            }
            document.writeTo(out)
        } finally { document.close() }
    }
}
