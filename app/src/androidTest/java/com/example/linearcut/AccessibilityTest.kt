package com.example.linearcut

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Report the failing screen/action and all currently composed semantics roots. */
internal fun ComposeTestRule.checkpoint(name: String, action: () -> Unit) {
    try {
        action()
    } catch (failure: Throwable) {
        if (failure !is AssertionError && failure !is Exception) throw failure
        val tree = runCatching {
            onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = Int.MAX_VALUE)
        }.getOrElse { "Semantics dump unavailable: $it" }
        throw AssertionError("Checkpoint: $name\n${failure.message}\nUnmerged semantics:\n$tree", failure)
    }
}

/**
 * Runs the official Android Accessibility Test Framework against the actual
 * Compose activity. The dependency requires Android 14 or newer; ordinary
 * integration tests remain usable on older supported Android versions.
 * This is not a substitute for a manual screen-reader or visual review.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 34)
@OptIn(ExperimentalTestApi::class)
class AccessibilityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun sampleWorkflowPassesAccessibilityChecks() {
        // Default validator runs checks from the root view. Do not suppress
        // findings; the test fails on framework-reported accessibility errors.
        compose.enableAccessibilityChecks()
        compose.checkpoint("Home initial viewport") {
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Home: scroll to Sample and open the project") {
            compose.onNodeWithTag("home").performScrollToNode(hasText("Sample"))
            compose.onNodeWithText("Sample").performClick()
        }
        compose.checkpoint("Setup: initial viewport and project details") {
            compose.onNodeWithTag("section-SETUP").assertIsSelected()
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Project details"))
            compose.onNodeWithText("Project details").assert(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
            )
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Setup: scroll to blade kerf and inspect cutting settings") {
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Blade kerf", substring = true))
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Setup: Next") {
            compose.onNodeWithTag("next").assertHasClickAction().performClick()
        }
        compose.checkpoint("Parts: initial viewport") {
            compose.onNodeWithTag("section-PARTS").assertIsSelected()
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Parts: scroll to finished length and inspect fields") {
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Finished length", substring = true))
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Parts: Next") {
            compose.onNodeWithTag("next").assertHasClickAction().performClick()
        }
        compose.checkpoint("Stock: initial viewport") {
            compose.onNodeWithTag("section-STOCK").assertIsSelected()
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Stock: scroll to stock length and inspect fields") {
            compose.onNodeWithTag("editor").performScrollToNode(hasText("Stock length", substring = true))
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Stock: Calculate") {
            compose.onNodeWithTag("calculate").assertHasClickAction().performClick()
        }
        compose.checkpoint("Results: completed calculation and status") {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("Proven optimal").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("section-RESULTS").assertIsSelected()
            compose.onNodeWithText("Calculation finished").assertIsDisplayed()
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        // Check the textual result, diagram, and preview controls rather than
        // limiting the audit to the first viewport after calculation.
        compose.checkpoint("Results: labelled cut diagram") {
            val diagram = "Schematic only; exact cut lengths are listed below"
            compose.onNodeWithTag("editor").performScrollToNode(hasContentDescription(diagram))
            compose.onNodeWithContentDescription(diagram).assertIsDisplayed()
            compose.onRoot().tryPerformAccessibilityChecks()
        }
        compose.checkpoint("Results: scroll to PDF preview and audit controls") {
            compose.onNodeWithTag("editor").performScrollToNode(hasText("PDF preview"))
            compose.onRoot().tryPerformAccessibilityChecks()
            compose.onNodeWithText("PDF preview").performClick()
        }
        compose.checkpoint("PDF preview dialog") {
            compose.onNodeWithText("Workshop report preview")
                .assertIsDisplayed().tryPerformAccessibilityChecks()
        }
    }

    @Test fun materialProfileDialogsPassAccessibilityChecks() {
        compose.enableAccessibilityChecks()
        compose.checkpoint("Home: open sample for material profiles") {
            compose.onNodeWithTag("home").performScrollToNode(hasText("Sample"))
            compose.onNodeWithText("Sample").performClick()
        }
        compose.checkpoint("Setup: open Save material profile") {
            compose.onNodeWithTag("editor").performScrollToNode(hasTestTag("save-profile"))
            compose.onNodeWithTag("save-profile").assertHasClickAction().performClick()
        }
        val name = "Accessibility test " + java.util.UUID.randomUUID().toString().take(8)
        compose.checkpoint("Save material profile dialog: name and save") {
            compose.onNodeWithText("Save material profile").assertIsDisplayed()
            compose.onNodeWithTag("profile-name").assertIsDisplayed().tryPerformAccessibilityChecks()
            compose.onNodeWithTag("profile-name").performTextReplacement(name)
            compose.onNodeWithTag("confirm-save-profile").assertIsEnabled().performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("confirm-save-profile").fetchSemanticsNodes().isEmpty()
            }
        }
        compose.checkpoint("Setup: open Material profiles chooser") {
            compose.onNodeWithTag("editor").performScrollToNode(hasTestTag("apply-profile"))
            compose.onNodeWithTag("apply-profile").assertHasClickAction().performClick()
        }
        compose.checkpoint("Material profiles chooser: select saved name and apply") {
            compose.onNodeWithTag("confirm-apply-profile").assertIsDisplayed()
            compose.onNodeWithText(name).assertIsDisplayed().tryPerformAccessibilityChecks()
            compose.onNodeWithText(name).performClick()
            compose.onNodeWithTag("confirm-apply-profile").assertIsEnabled()
                .tryPerformAccessibilityChecks().performClick()
        }
        compose.checkpoint("Apply profile confirmation") {
            compose.onNodeWithTag("apply-profile-confirmed").assertIsEnabled()
                .tryPerformAccessibilityChecks().performClick()
            compose.onNodeWithTag("apply-profile-confirmed").assertDoesNotExist()
        }
    }
}
