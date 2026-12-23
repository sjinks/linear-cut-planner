package com.example.linearcut

import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

/**
 * Exercises the real activity with Android's system font setting at 200%.
 * The outer rule sets the value before launching the activity and restores
 * the previous value even after a failing test. Run on a test device only.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 34)
class LargeFontTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ).bufferedReader().use { it.readText().trim() }

    private val fontScaleRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val previous = shell("settings get system font_scale")
                require(previous == "null" || previous.toFloatOrNull()?.isFinite() == true)
                try {
                    shell("settings put system font_scale 2.0")
                    base.evaluate()
                } finally {
                    if (previous == "null") shell("settings delete system font_scale")
                    else shell("settings put system font_scale ${previous.toFloat()}")
                }
            }
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fontScaleRule).around(compose)

    private fun assertTextNotClipped(text: String) {
        val result = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
        assertTrue("No text layout available: $text", result.isNotEmpty())
        val overflow = result.filter { it.hasVisualOverflow }
        val measurements = overflow.joinToString { layout ->
            "size=${layout.size}, constraints=${layout.layoutInput.constraints}, " +
                "lines=${layout.lineCount}, widthOverflow=${layout.didOverflowWidth}, " +
                "heightOverflow=${layout.didOverflowHeight}"
        }
        assertTrue("Text layout overflow: $text; $measurements", overflow.isEmpty())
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
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Project name"))
            compose.onNodeWithText("Project name").assertIsDisplayed()
            compose.onNodeWithTag("next").assertIsDisplayed().performClick()
        }
        compose.checkpoint("200% font scale: Parts, finished length and Next") {
            compose.onNodeWithTag("section-PARTS").assertIsSelected()
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Finished length", substring = true))
            compose.onAllNodesWithText("Finished length", substring = true).onFirst().assertIsDisplayed()
            compose.onNodeWithTag("next").assertIsDisplayed().performClick()
        }
        compose.checkpoint("200% font scale: Stock, stock length and Calculate") {
            compose.onNodeWithTag("section-STOCK").assertIsSelected()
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
            compose.onNodeWithTag("editor").performScrollToNode(hasText("PDF preview"))
            assertTextNotClipped("PDF preview")
            assertTextNotClipped("Calculation finished")
            compose.onNodeWithTag("calculate").assertIsDisplayed()
        }
    }
}
