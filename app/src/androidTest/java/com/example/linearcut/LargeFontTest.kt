package com.example.linearcut

import android.app.LocaleManager
import android.os.LocaleList
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.MultiParagraph
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

/**
 * Exercises the real activity with Android's system font setting at 200%.
 * The outer rule sets font scale and app locale before launching the activity
 * and restores both even after a failing test. Run on a test device only.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 34)
class LargeFontTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    ).bufferedReader().use { it.readText().trim() }

    private val fontScaleRule = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                val previous = shell("settings get system font_scale")
                require(previous == "null" || previous.toFloatOrNull()?.isFinite() == true)
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                val localeManager = requireNotNull(context.getSystemService(LocaleManager::class.java))
                val previousLocales = localeManager.applicationLocales
                val language = if (description.methodName ==
                    "ukrainianTabsRemainReachableAt200PercentFontScale"
                ) {
                    "uk"
                } else {
                    "en"
                }
                try {
                    localeManager.applicationLocales = LocaleList.forLanguageTags(language)
                    shell("settings put system font_scale 2.0")
                    base.evaluate()
                } finally {
                    try {
                        if (previous == "null") {
                            shell("settings delete system font_scale")
                        } else {
                            shell("settings put system font_scale ${previous.toFloat()}")
                        }
                    } finally {
                        localeManager.applicationLocales = previousLocales
                    }
                }
            }
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(fontScaleRule).around(compose)

    private fun assertTextNotClipped(text: String, ancestorTag: String? = null) {
        val results = mutableListOf<TextLayoutResult>()
        val matcher = if (ancestorTag == null) {
            hasText(text)
        } else {
            hasText(text) and hasAnyAncestor(hasTestTag(ancestorTag))
        }
        val node = compose.onNode(matcher, useUnmergedTree = true).assertIsDisplayed()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        assertTrue("No text layout available: $text", results.isNotEmpty())
        val visible = node.fetchSemanticsNode().boundsInRoot
        for (layout in results) {
            // Compose 1.9.3's ParagraphLayoutCache slowCreateTextLayoutResultOrNull
            // reconstructs a MultiParagraph from the *available* constraints
            // but returns the smaller actual measured layoutSize. Consequently
            // didOverflowWidth (size.width < multiParagraph.width) can be true
            // even when the complete label fits its measured box.
            val actual = layout.multiParagraph
            val size = layout.size
            val diagnostics = "text=$text size=$size visible=$visible " +
                "constraints=${layout.layoutInput.constraints} paragraphWidth=${actual.width} " +
                "lines=${actual.lineCount} lineWidths=${(0 until actual.lineCount).map(actual::getLineWidth)}"
            assertFalse("Text height overflow: $diagnostics", layout.didOverflowHeight)
            // A one-pixel tolerance accounts for converting float text geometry
            // to the actual integer pixels measured by Compose.
            assertTrue(
                "Text node is not fully visible: $diagnostics",
                visible.width + 1f >= size.width && visible.height + 1f >= size.height
            )
            assertTrue("Text layout has no lines: $diagnostics", actual.lineCount > 0)
            assertTrue(
                "Text did not fit its measured box: $diagnostics",
                (0 until actual.lineCount).all { line ->
                    actual.getLineWidth(line) <= size.width + 1f &&
                        actual.getLineRight(line) - actual.getLineLeft(line) <= size.width + 1f
                }
            )

            // For a width-only mismatch, recompute the same text with the measured
            // width and height. Accept only when all lines and content fit with
            // the actual box constraints, rather than merely disabling the flag.
            val measured = if (layout.didOverflowWidth) {
                assertTrue(
                    "Unexpected width overflow: $diagnostics",
                    layout.layoutInput.constraints.maxWidth > size.width && actual.width > size.width
                )
                MultiParagraph(
                    actual.intrinsics,
                    Constraints(maxWidth = size.width, maxHeight = size.height),
                    layout.layoutInput.maxLines,
                    layout.layoutInput.overflow
                )
            } else {
                actual
            }
            assertFalse("Text exceeds allowed lines: $diagnostics", measured.didExceedMaxLines)
            assertEquals("Text reflowed outside its measured box: $diagnostics", actual.lineCount, measured.lineCount)
            assertTrue(
                "Incomplete or clipped text: $diagnostics",
                measured.getLineEnd(measured.lineCount - 1) == layout.layoutInput.text.length &&
                    (0 until measured.lineCount).all { line ->
                        !measured.isLineEllipsized(line) &&
                            measured.getLineLeft(line) >= -1f &&
                            measured.getLineRight(line) <= size.width + 1f &&
                            measured.getLineTop(line) >= -1f &&
                            measured.getLineBottom(line) <= size.height + 1f
                    }
            )
        }
    }

    @Test fun guidedWorkflowRemainsReachableAt200PercentFontScale() {
        compose.checkpoint("200% font scale: verify real system configuration") {
            compose.waitUntil(5_000) {
                compose.activity.resources.configuration.fontScale == 2.0f
            }
            assertEquals(2.0f, compose.activity.resources.configuration.fontScale, 0.01f)
        }
        compose.checkpoint("200% font scale: Home Sample button") {
            compose.onNodeWithTag("home").performScrollToNode(hasText("Sample"))
            assertTextNotClipped("Sample")
            compose.onNodeWithText("Sample").performClick()
        }
        compose.checkpoint("200% font scale: Setup, project name and Next") {
            compose.onNodeWithTag("section-SETUP").assertIsSelected()
            assertTextNotClipped("Setup", "section-SETUP")
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Project name"))
            compose.onNodeWithText("Project name").assertIsDisplayed()
            compose.onNodeWithTag("next").assertIsDisplayed().performClick()
        }
        compose.checkpoint("200% font scale: Parts, finished length and Next") {
            compose.onNodeWithTag("section-PARTS").assertIsSelected()
            assertTextNotClipped("Parts", "section-PARTS")
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Finished length", substring = true))
            compose.onAllNodesWithText("Finished length", substring = true).onFirst().assertIsDisplayed()
            compose.onNodeWithTag("next").assertIsDisplayed().performClick()
        }
        compose.checkpoint("200% font scale: Stock, stock length and Calculate") {
            compose.onNodeWithTag("section-STOCK").assertIsSelected()
            assertTextNotClipped("Stock", "section-STOCK")
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Stock length", substring = true))
            compose.onAllNodesWithText("Stock length", substring = true).onFirst().assertIsDisplayed()
            assertTextNotClipped("Calculate")
            compose.onNodeWithTag("calculate").assertIsDisplayed().performClick()
        }
        compose.checkpoint("200% font scale: Results, PDF preview and status") {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("Proven optimal").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("section-RESULTS").assertIsSelected()
            assertTextNotClipped("Plan", "section-RESULTS")
            compose.onNodeWithTag("editor").performScrollToNode(hasText("PDF preview"))
            assertTextNotClipped("PDF preview")
            assertTextNotClipped("Calculation finished")
            compose.onNodeWithTag("calculate").assertIsDisplayed()
        }
    }

    @Test fun ukrainianTabsRemainReachableAt200PercentFontScale() {
        compose.checkpoint("Ukrainian 200%: verify actual activity locale and font scale") {
            compose.waitUntil(5_000) {
                val configuration = compose.activity.resources.configuration
                configuration.fontScale == 2.0f && configuration.locales[0].language == "uk"
            }
            compose.onNodeWithTag("home").performScrollToNode(hasText("Приклад"))
            assertTextNotClipped("Приклад")
            compose.onNodeWithText("Приклад").performClick()
        }
        fun selected(section: String, label: String) {
            val tag = "section-$section"
            compose.onNodeWithTag(tag).assertIsSelected().assertIsDisplayed()
            assertTextNotClipped(label, tag)
        }
        compose.checkpoint("Ukrainian 200%: direct navigation to offscreen Plan and back") {
            selected("SETUP", "Параметри")
            compose.onNodeWithTag("section-RESULTS").performScrollTo().assertIsDisplayed().performClick()
            selected("RESULTS", "План")
            compose.onNodeWithTag("section-SETUP").performScrollTo().assertIsDisplayed().performClick()
            selected("SETUP", "Параметри")
        }
        compose.checkpoint("Ukrainian 200%: guided navigation and calculated plan") {
            compose.onNodeWithTag("next").assertIsDisplayed().performClick()
            selected("PARTS", "Деталі")
            compose.onNodeWithTag("next").assertIsDisplayed().performClick()
            selected("STOCK", "Заготовки")
            assertTextNotClipped("Розрахувати")
            compose.onNodeWithTag("calculate").assertIsDisplayed().performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("Розрахунок завершено").fetchSemanticsNodes().isNotEmpty()
            }
            selected("RESULTS", "План")
            assertTextNotClipped("Розрахунок завершено")
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Доведено оптимальний"))
            assertTextNotClipped("Доведено оптимальний")
        }
    }
}
