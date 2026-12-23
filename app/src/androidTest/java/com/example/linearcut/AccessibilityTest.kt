package com.example.linearcut

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("home").performScrollToNode(hasText("Sample"))
        compose.onNodeWithText("Sample").performClick()
        compose.onNodeWithTag("section-SETUP").assertIsSelected()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Project details"))
        compose.onNodeWithText("Project details").assert(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        )
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Blade kerf", substring = true))
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("next").assertHasClickAction().performClick()
        compose.onNodeWithTag("section-PARTS").assertIsSelected()
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Finished length", substring = true))
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("next").assertHasClickAction().performClick()
        compose.onNodeWithTag("section-STOCK").assertIsSelected()
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Stock length", substring = true))
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("calculate").assertHasClickAction().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Proven optimal").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("section-RESULTS").assertIsSelected()
        compose.onNodeWithText("Calculation finished").assertIsDisplayed()
        compose.onRoot().tryPerformAccessibilityChecks()
        // Check the textual result, diagram, and preview controls rather than
        // limiting the audit to the first viewport after calculation.
        val diagram = "Schematic only; exact cut lengths are listed below"
        compose.onNodeWithTag("editor").performScrollToNode(hasContentDescription(diagram))
        compose.onNodeWithContentDescription(diagram).assertIsDisplayed()
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("PDF preview"))
        compose.onRoot().tryPerformAccessibilityChecks()
        compose.onNodeWithText("PDF preview").performClick()
        compose.onNodeWithText("Workshop report preview")
            .assertIsDisplayed().tryPerformAccessibilityChecks()
    }

    @Test fun materialProfileDialogsPassAccessibilityChecks() {
        compose.enableAccessibilityChecks()
        compose.onNodeWithTag("home").performScrollToNode(hasText("Sample"))
        compose.onNodeWithText("Sample").performClick()
        compose.onNodeWithTag("editor").performScrollToNode(hasTestTag("save-profile"))
        compose.onNodeWithTag("save-profile").assertHasClickAction().performClick()
        compose.onNodeWithText("Save material profile").assertIsDisplayed()
        compose.onNodeWithTag("profile-name").assertIsDisplayed().tryPerformAccessibilityChecks()
        val name = "Accessibility test " + java.util.UUID.randomUUID().toString().take(8)
        compose.onNodeWithTag("profile-name").performTextReplacement(name)
        compose.onNodeWithTag("confirm-save-profile").assertIsEnabled().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("confirm-save-profile").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("editor").performScrollToNode(hasTestTag("apply-profile"))
        compose.onNodeWithTag("apply-profile").assertHasClickAction().performClick()
        compose.onNodeWithTag("confirm-apply-profile").assertIsDisplayed()
        compose.onNodeWithText(name).assertIsDisplayed().tryPerformAccessibilityChecks()
        compose.onNodeWithText(name).performClick()
        compose.onNodeWithTag("confirm-apply-profile").assertIsEnabled()
            .tryPerformAccessibilityChecks().performClick()
        compose.onNodeWithTag("apply-profile-confirmed").assertIsEnabled()
            .tryPerformAccessibilityChecks().performClick()
        compose.onNodeWithTag("apply-profile-confirmed").assertDoesNotExist()
    }
}
