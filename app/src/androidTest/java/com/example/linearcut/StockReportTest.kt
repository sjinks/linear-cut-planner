package com.example.linearcut

import android.content.Context
import android.content.res.Configuration
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Outcome
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.PlanValidator
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.Solver
import com.example.linearcut.solver.StockRow
import com.example.linearcut.solver.UnitKind
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StockReportTest {
    private fun context(language: String): Context {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
        return base.createConfigurationContext(config)
    }

    private fun project(sameOrigin: Boolean): Project {
        val title = if (sameOrigin) "Duplicate" else ""
        return Project(
            "p",
            "Report fixture",
            UnitKind.MM,
            "UAH",
            0,
            listOf(
                Group(
                    "g",
                    "Profile",
                    3 * MM,
                    0,
                    0,
                    300 * MM,
                    listOf(PartRow("a", "A", 4000 * MM, 1), PartRow("b", "B", 3500 * MM, 1)),
                    listOf(
                        StockRow("s1", title, 6000 * MM, Origin.EXISTING, 1),
                        StockRow(
                            "s2",
                            title,
                            6000 * MM,
                            if (sameOrigin) Origin.EXISTING else Origin.PURCHASE,
                            if (sameOrigin) 1 else null
                        )
                    )
                )
            )
        )
    }

    @Test fun blankAndDuplicateLabelsIdentifyStockAndBarInBothLanguages() {
        for (sameOrigin in listOf(false, true)) {
            val project = project(sameOrigin)
            val plan = requireNotNull(Solver.solve(project, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan)
            assertEquals(Outcome.OPTIMAL, plan.outcome)
            assertNull(PlanValidator.validate(project, plan))
            assertEquals(if (sameOrigin) 0L else 6000 * MM, plan.totals.purchased)
            assertEquals(7500 * MM, plan.totals.finished)
            assertEquals(6 * MM, plan.totals.kerf)
            assertEquals(4494 * MM, plan.totals.reusable)
            assertEquals(2, plan.groups.single().bars.size)
            assertEquals(setOf("s1", "s2"), plan.groups.single().bars.map { it.stockId }.toSet())

            for (language in listOf("en", "uk")) {
                val context = context(language)
                val lines = Reports.summary(context, project, plan)
                val existing = if (language == "uk") "Наявні заготовки" else "Existing stock"
                val purchase = if (language == "uk") "Заготовки для закупівлі" else "Purchase stock"
                val mm = if (language == "uk") "мм" else "mm"
                val number = if (language == "uk") "№" else "#"
                val suffix = if (sameOrigin) " — Duplicate" else ""
                val origin2 = if (sameOrigin) existing else purchase
                val summaries = listOf(
                    "[1.1] $existing: 1 × 6000 $mm$suffix",
                    "[1.2] $origin2: 1 × 6000 $mm$suffix" +
                        if (sameOrigin) {
                            ""
                        } else if (language ==
                            "uk"
                        ) {
                            " (невідомо за заготовку)"
                        } else {
                            " (unknown per bar)"
                        }
                )
                val headings = listOf(
                    "[1.1] ${number}1, $existing, 6000 $mm$suffix",
                    "[1.2] ${number}1, $origin2, 6000 $mm$suffix"
                )
                assertEquals(summaries + headings, lines.filter { it.startsWith("[") })
                // Create the actual A4 document via the normal exporter, and open it.
                // Text assertions above cover the exact lines handed to the renderer.
                val file = File.createTempFile("stock-report", ".pdf", context.cacheDir)
                try {
                    file.outputStream().use { Reports.pdf(context, project, plan, it, false) }
                    PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                        assertEquals(1, renderer.pageCount)
                        renderer.openPage(0).use { page ->
                            assertEquals(595, page.width)
                            assertEquals(842, page.height)
                        }
                    }
                } finally {
                    file.delete()
                }
            }
        }
    }

    @Test fun referencesDistinguishGroupsAndRemainStableAcrossModes() {
        val project = project(false)
        val group = project.groups.single()
        val second = group.copy(
            id = "g2",
            parts = group.parts.map { it.copy(id = it.id + "2") },
            stock = group.stock.map { it.copy(id = it.id + "2") }
        )
        val two = project.copy(groups = listOf(group, second))
        val context = context("en")
        val available = requireNotNull(Solver.solve(two, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan)
        val purchase = requireNotNull(Solver.solve(two, Mode.PURCHASE_ONLY, Objective.PURCHASE_LENGTH).plan)
        assertEquals(Outcome.OPTIMAL, available.outcome)
        assertEquals(Outcome.OPTIMAL, purchase.outcome)
        val availableLines = Reports.summary(context, two, available)
        val purchaseLines = Reports.summary(context, two, purchase)
        for (groupIndex in 1..2) {
            assertEquals(2, availableLines.count { it.startsWith("[$groupIndex.1]") })
            assertEquals(2, availableLines.count { it.startsWith("[$groupIndex.2]") })
            assertFalse(purchaseLines.any { it.startsWith("[$groupIndex.1]") })
            assertTrue(purchaseLines.any { it.startsWith("[$groupIndex.2] Purchase stock: 2 × 6000 mm") })
            for (ordinal in 1..2) {
                assertTrue(purchaseLines.contains("[$groupIndex.2] #$ordinal, Purchase stock, 6000 mm"))
            }
        }
    }
}
