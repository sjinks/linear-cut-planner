package com.example.linearcut

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.Solver
import com.example.linearcut.solver.UnitKind
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntegrationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun offlineSampleFlow() {
        compose.onNodeWithText("Sample").performClick()
        compose.onNodeWithTag("section-SETUP").assertIsSelected()
        compose.onNodeWithText("Project details").assertIsDisplayed()
        val labels = listOf("SETUP" to "Setup", "PARTS" to "Parts", "STOCK" to "Stock", "RESULTS" to "Plan")
        val bounds = labels.map { (section, label) ->
            compose.onNodeWithTag("section-$section").assertIsDisplayed()
                .assert(hasText(label)).assertHasClickAction().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(bounds.zipWithNext().all { (left, right) -> left.right <= right.left + 1f })
        assertTrue(bounds.all { kotlin.math.abs(it.top - bounds.first().top) <= 1f })
        compose.onNodeWithTag("calculate").assertDoesNotExist()
        compose.onNodeWithTag("next").assertIsDisplayed().performClick()
        compose.onNodeWithTag("section-PARTS").assertIsSelected()
        compose.onNodeWithTag("calculate").assertDoesNotExist()
        // Users may jump between sections without losing the guided Next flow.
        compose.onNodeWithTag("section-SETUP").performClick()
        compose.onNodeWithTag("section-SETUP").assertIsSelected()
        compose.onNodeWithTag("section-PARTS").performClick()
        compose.onNodeWithTag("next").assertIsDisplayed().performClick()
        compose.onNodeWithTag("section-STOCK").assertIsSelected()
        compose.onNodeWithTag("next").assertDoesNotExist()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("[1.1] Purchase stock"))
        compose.onNodeWithText("[1.1] Purchase stock").assertIsDisplayed()
        // Calculate is the final input action and opens Results automatically.
        compose.onNodeWithTag("calculate").assertIsDisplayed().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Proven optimal").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("section-RESULTS").assertIsSelected()
        compose.onNodeWithText("Proven optimal").assertIsDisplayed()
        compose.onNodeWithText("Calculation finished").assertIsDisplayed()
        compose.onNodeWithTag("calculate").assert(hasText("Recalculate"))
        // The user-visible summary and bar heading use the same stock-row reference.
        for (line in listOf(
            "[1.1] Purchase stock: 1 × 6000 mm — 6 m bar",
            "[1.1] #1, Purchase stock, 6000 mm — 6 m bar"
        )) {
            compose.onNodeWithTag("editor").performScrollToNode(hasText(line))
            compose.onNodeWithText(line).assertIsDisplayed()
        }
        compose.onNodeWithTag("editor").performScrollToNode(hasText("PDF preview"))
        compose.onNodeWithText("PDF preview").performClick()
        compose.onNodeWithText("Workshop report preview").assertIsDisplayed()
    }

    @Test fun csvImportAndStockEditsSurviveSectionChanges() {
        compose.onNodeWithText("New project").performClick()
        compose.onNodeWithTag("next").performClick()

        fun openPreview() {
            compose.onNodeWithTag("editor").performScrollToNode(hasText("CSV / Paste"))
            compose.onNodeWithText("CSV / Paste").performClick()
            val field = hasText("Paste label,length,quantity") and hasSetTextAction()
            compose.onNodeWithTag("csv-import-list").performScrollToNode(field)
            compose.onNode(field).performTextReplacement("label,length,quantity\nBrace,1250,2\n")
            val activity = compose.activity
            compose.runOnUiThread {
                WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    .hide(WindowInsetsCompat.Type.ime())
            }
            compose.onNodeWithTag("csv-import-list").performScrollToNode(hasText("Preview"))
            compose.onNodeWithText("Preview").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Import").fetchSemanticsNodes().singleOrNull()
                    ?.config?.getOrNull(SemanticsProperties.Disabled) == null &&
                    compose.onAllNodesWithText("Import").fetchSemanticsNodes().size == 1
            }
            compose.onNodeWithText("Import").assertIsEnabled()
        }

        openPreview()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag(
            "editor"
        ).performScrollToNode(hasText("Add the finished lengths you need, or import a spreadsheet.", substring = true))
        compose.onNodeWithText(
            "Add the finished lengths you need, or import a spreadsheet.",
            substring = true
        ).assertIsDisplayed()

        val editor = hasAnyAncestor(hasTestTag("editor"))
        compose.onNodeWithTag("editor").performScrollToNode(hasText("0 pieces"))
        compose.onNode(editor and hasText("0 pieces")).assertIsDisplayed()

        openPreview()
        compose.onNodeWithText("Import").performClick()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("2 pieces"))
        compose.onNode(editor and hasText("2 pieces")).assertIsDisplayed()
        assertFieldValue("Part label", "Brace")
        assertFieldValue("Quantity", "2")
        editField("Quantity", "3")
        compose.onNodeWithTag("next").performClick()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Add purchase"))
        compose.onNodeWithText("Add purchase").performClick()
        editField("Stock label", "Bar")
        editField("Stock length (mm)", "4000")
        compose.onNodeWithTag("section-PARTS").performClick()
        assertFieldValue("Quantity", "3")
        compose.onNodeWithTag("section-STOCK").performClick()
        assertFieldValue("Stock label", "Bar")
        assertFieldValue("Stock length (mm)", "4000")
        compose.onNodeWithTag("calculate").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Proven optimal").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("section-RESULTS").assertIsSelected()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("[1.1] #1, Purchase stock, 4000 mm — Bar"))
        compose.onNodeWithText("[1.1] #1, Purchase stock, 4000 mm — Bar").assertIsDisplayed()
    }

    @Test fun homeSecondaryActionsAlignWithFullWidthProfilesButton() {
        compose.onNodeWithTag("home").performScrollToNode(hasTestTag("global-profiles"))
        val sample = compose.onNodeWithTag("home-sample").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val restore = compose.onNodeWithTag("home-restore").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val profiles = compose.onNodeWithTag("global-profiles").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(sample.width, restore.width, 1f)
        assertEquals(sample.left, profiles.left, 1f)
        assertEquals(restore.right, profiles.right, 1f)
        assertEquals(sample.top, restore.top, 1f)
        assertTrue(sample.right < restore.left)
    }

    @Test fun emptyProjectHasVisibleValidationFeedback() {
        compose.onNodeWithText("New project").performClick()
        val blankGroup = hasText("New material") and isSelected()
        compose.onNodeWithTag("editor").performScrollToNode(blankGroup)
        compose.onNode(blankGroup).assertIsDisplayed()
        compose.onNodeWithTag("section-STOCK").performClick()
        compose.onNodeWithTag("calculate").assertIsDisplayed().performClick()
        compose.onNodeWithText("Dismiss").assertIsDisplayed()
        val message = compose.onNodeWithTag(
            "message-text",
            useUnmergedTree = true
        ).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val dismiss = compose.onNodeWithTag(
            "message-action",
            useUnmergedTree = true
        ).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(message.left, dismiss.left, 1f)
        compose.onNodeWithText("Proven optimal").assertDoesNotExist()
    }

    private fun assertFieldValue(label: String, expected: String) {
        val field = hasText(label) and hasSetTextAction()
        compose.onNodeWithTag("editor").performScrollToNode(field)
        val actual = compose.onNode(field).assertIsDisplayed().fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.EditableText)?.text
        // EditableText may also carry selection/composition style annotations.
        // Assert exact user-visible text content, and never accept absent text.
        assertNotNull("Editable text missing: $label", actual)
        assertEquals("Unexpected editable text: $label", expected, actual)
    }

    private fun editField(label: String, value: String) = compose.checkpoint("Edit field: $label") {
        val field = hasText(label) and hasSetTextAction()
        compose.onNodeWithTag("editor").performScrollToNode(field)
        // Opening the IME changes the editor viewport. Focus the actual
        // field first, then send replacement text after Compose settles.
        compose.onNode(field).assertIsDisplayed().performClick()
        compose.onNode(field).assertIsFocused()
        compose.waitForIdle()
        compose.onNode(field).performTextReplacement(value)
        // Never hide the IME before the edit has been observed. This also
        // distinguishes failed text entry from a value lost on navigation.
        compose.waitUntil(5_000) {
            compose.onAllNodes(field).fetchSemanticsNodes().singleOrNull()
                ?.config?.getOrNull(SemanticsProperties.EditableText)?.text == value
        }
        val activity = compose.activity
        compose.runOnUiThread {
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .hide(WindowInsetsCompat.Type.ime())
        }
        compose.waitUntil(5_000) { compose.onNodeWithTag("section-SETUP").isDisplayed() }
        // Check that the committed value, not just the text entry action, took effect.
        assertFieldValue(label, value)
    }

    @Test fun globalProfileCreatesPopulatedGroupWithoutChangingExistingGroup() {
        val suffix = java.util.UUID.randomUUID().toString().take(8)
        val profileName = "Template $suffix"
        val materialName = "Pipe $suffix"
        val projectName = "Direct $suffix"
        compose.onNodeWithTag("home").performScrollToNode(hasTestTag("global-profiles"))
        compose.onNodeWithTag("global-profiles").performClick()
        compose.onNodeWithTag("create-profile").performClick()
        compose.onNodeWithTag("library-profile-name").performTextReplacement(profileName)
        compose.onNodeWithTag("library-profile-material").performScrollTo().performTextReplacement(materialName)
        compose.onNode(
            hasText("Blade kerf (mm)") and hasSetTextAction()
        ).performScrollTo().performTextReplacement("3.175")
        compose.onNodeWithTag("library-profile-lengths").performScrollTo().performTextReplacement("3048")
        val activity = compose.activity
        compose.runOnUiThread {
            WindowCompat.getInsetsController(
                activity.window,
                activity.window.decorView
            ).hide(WindowInsetsCompat.Type.ime())
        }
        compose.onNodeWithTag("library-profile-save").assertIsEnabled().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("library-profile-save").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("profile-library").performScrollToNode(hasText(profileName))
        compose.onNodeWithText(profileName).assertIsDisplayed()
        compose.onNodeWithTag("profile-library").performScrollToNode(hasText("Projects"))
        compose.onNodeWithText("Projects").performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("home").performScrollToNode(hasText("Sample"))
        compose.onNodeWithText("Sample").performClick()
        editField("Project name", projectName)
        // Existing sample already has real part/stock rows; direct creation must not alter those.
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Add from $profileName"))
        compose.onNodeWithText("Add from $profileName").assertIsDisplayed().performClick()
        val selectedGroup = hasText(materialName) and isSelected()
        compose.onNodeWithTag("editor").performScrollToNode(selectedGroup)
        compose.onNode(selectedGroup).assertIsDisplayed()
        assertFieldValue("Group name", materialName)
        assertFieldValue(
            "Blade kerf (mm)",
            "3.175".replace('.', java.text.DecimalFormatSymbols.getInstance().decimalSeparator)
        )
        val db = ProjectDatabase.open(InstrumentationRegistry.getInstrumentation().targetContext)
        try {
            var persisted: Project? = null
            compose.waitUntil(5_000) {
                persisted =
                    runBlocking {
                        db.projects().all().first().firstOrNull {
                            it.name == projectName
                        }?.let { ProjectJson.decode(it.snapshot) }
                    }
                persisted?.groups?.size == 2
            }
            val (original, created) = requireNotNull(persisted).groups
            assertEquals("Steel profile", original.label)
            assertEquals(3, original.parts.size)
            assertEquals(6000 * MM, original.stock.single().length)
            assertEquals(1200L, original.stock.single().price)
            assertEquals(materialName, created.label)
            assertEquals(3_175_000L, created.kerf)
            assertTrue(created.parts.isEmpty())
            assertEquals(3048 * MM, created.stock.single().length)
            assertNull(created.stock.single().quantity)
            assertNull(created.stock.single().price)
        } finally {
            db.close()
        }
    }

    @Test fun materialProfileReusedInNewProjectAfterActivityRecreation() {
        val suffix = java.util.UUID.randomUUID().toString().take(8)
        val profileName = "Preset $suffix"
        val targetName = "Reuse $suffix"
        val materialName = "Steel $suffix"
        compose.onNodeWithTag("home").performScrollToNode(hasText("Sample"))
        compose.onNodeWithText("Sample").performClick()
        editField("Group name", materialName)
        val kerfText = "2.75".replace('.', java.text.DecimalFormatSymbols.getInstance().decimalSeparator)
        editField("Blade kerf (mm)", kerfText)
        compose.onNodeWithTag("section-STOCK").performClick()
        // The source job has parts, a non-zero purchase price, a purchase
        // quantity limit and a physical stock row. None of those may leak.
        editField("Maximum (blank = unlimited)", "7")
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Add existing"))
        compose.onNodeWithText("Add existing").performClick()
        compose.onNodeWithTag("section-SETUP").performClick()
        compose.checkpoint("Profile source: verify edited values survived leaving Setup") {
            assertFieldValue("Group name", materialName)
            assertFieldValue("Blade kerf (mm)", kerfText)
        }
        compose.onNodeWithTag("editor").performScrollToNode(hasTestTag("save-profile"))
        compose.onNodeWithTag("save-profile").performClick()
        compose.onNodeWithTag("profile-name").performTextReplacement(profileName)
        compose.onNodeWithTag("confirm-save-profile").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("confirm-save-profile").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag("editor").performScrollToNode(hasText("Projects"))
        compose.onNodeWithText("Projects").performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("home").performScrollToNode(hasTestTag("global-profiles"))
        compose.onNodeWithTag("global-profiles").performClick()
        compose.onNodeWithTag("profile-library").performScrollToNode(hasText(profileName))
        compose.onNodeWithText(profileName).assertIsDisplayed()
        compose.onNodeWithTag("profile-library").performScrollToNode(hasText("Projects"))
        compose.onNodeWithText("Projects").performClick()
        compose.onNodeWithTag("home").performScrollToNode(hasText("New project"))
        compose.onNodeWithText("New project").performClick()
        editField("Project name", targetName)
        compose.onNodeWithTag("editor").performScrollToNode(hasTestTag("apply-profile"))
        compose.onNodeWithTag("apply-profile").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(profileName).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(profileName).performClick()
        compose.onNodeWithTag("confirm-apply-profile").performClick()
        compose.onNodeWithTag("apply-profile-confirmed").performClick()
        compose.checkpoint("Profile target: verify material and exact kerf applied") {
            assertFieldValue("Project name", targetName)
            assertFieldValue("Group name", materialName)
            assertFieldValue("Blade kerf (mm)", kerfText)
        }
        compose.onNodeWithTag("section-STOCK").performClick()
        compose.checkpoint("Profile target: verify purchase length and cleared quantity and price") {
            assertFieldValue("Stock length (mm)", "6000")
            assertFieldValue("Maximum (blank = unlimited)", "")
            assertFieldValue("Price per bar (USD, blank = unknown)", "")
        }

        // Observe the independently stored project written by the real UI.
        // Do not infer isolation merely from rows currently in a lazy viewport.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = ProjectDatabase.open(context)
        try {
            var persisted: Project? = null
            compose.checkpoint("Profile target: observe persisted application") {
                try {
                    // A stock row marks profile application on this previously
                    // empty project. Wait for that committed event; assert the
                    // exact kerf below so incorrect data cannot masquerade as
                    // a generic polling timeout.
                    compose.waitUntil(5_000) {
                        persisted = runBlocking {
                            db.projects().all().first().firstOrNull { it.name == targetName }
                                ?.let { ProjectJson.decode(it.snapshot) }
                        }
                        persisted?.groups?.singleOrNull()?.stock?.isNotEmpty() == true
                    }
                } catch (failure: ComposeTimeoutException) {
                    throw AssertionError("No persisted applied profile in $targetName; observed: $persisted", failure)
                }
            }
            val applied = requireNotNull(persisted).groups.single()
            assertEquals(materialName, applied.label)
            assertEquals(2_750_000L, applied.kerf)
            assertEquals(0L, applied.startTrim)
            assertEquals(0L, applied.endTrim)
            assertEquals(300 * MM, applied.threshold)
            assertTrue(applied.parts.isEmpty())
            val stock = applied.stock.single()
            assertEquals(Origin.PURCHASE, stock.origin)
            assertEquals(6000 * MM, stock.length)
            assertNull(stock.quantity)
            assertNull(stock.price)
        } finally {
            db.close()
        }
    }

    @Test fun ukrainianResourcesAreAvailable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val config = android.content.res.Configuration(context.resources.configuration)
        config.setLocale(java.util.Locale.forLanguageTag("uk"))
        val localized = context.createConfigurationContext(config)
        assertEquals("Розрахувати", localized.getString(R.string.ui_calculate))
        assertEquals("Параметри", localized.getString(R.string.ui_nav_setup))
        assertEquals("Деталі", localized.getString(R.string.ui_parts))
        assertEquals("Заготовки", localized.getString(R.string.ui_stock))
        assertEquals("План", localized.getString(R.string.ui_nav_plan))
        assertEquals("2 деталі", localized.resources.getQuantityString(R.plurals.ui_count_pieces, 2, 2))
        assertEquals("5 деталей", localized.resources.getQuantityString(R.plurals.ui_count_pieces, 5, 5))
        val p = newProject(true)
        val plan = Solver.solve(p, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan!!
        val report = Reports.summary(localized, p, plan)
        assertTrue(report.any { it.contains("291 мм") })
        assertTrue(report.contains("Доведено оптимальний"))
        val output = ByteArrayOutputStream()
        Reports.pdf(localized, p, plan, output, false)
        assertTrue(output.size() > 0)
    }

    @Test fun roomSnapshotRestoresAndRejectsInvalidBackup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, ProjectDatabase::class.java).build()
        try {
            val p = newProject(true)
            db.projects().put(StoredProject(p.id, p.name, 1, ProjectJson.encode(p)))
            val persisted = db.projects().get(p.id)!!
            assertEquals(p, ProjectJson.decode(persisted.snapshot))
            val restored = ProjectJson.decode(persisted.snapshot, true)
            assertNotEquals(p.id, restored.id)
            assertEquals(p.groups, restored.groups)
            val empty = newProject(false)
            assertEquals(empty.groups, ProjectJson.decode(ProjectJson.encode(empty), true).groups)
            assertTrue(
                runCatching {
                    ProjectJson.decode(persisted.snapshot.replace("\"schema\":1", "\"schema\":2"), true)
                }.isFailure
            )
            assertNotNull(db.projects().get(p.id))
        } finally {
            db.close()
        }
    }

    @Test fun persistedDraftSurvivesDatabaseReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-" + java.util.UUID.randomUUID() + ".db"
        val p = newProject(true).copy(revision = 12)
        val drafts = org.json.JSONObject(mapOf(p.groups.first().parts.first().id + "length" to "12,")).toString()
        try {
            val first = Room.databaseBuilder(context, ProjectDatabase::class.java, name).build()
            try {
                first.projects().put(StoredProject(p.id, p.name, 1, ProjectJson.encode(p), drafts))
            } finally {
                first.close()
            }
            val second = Room.databaseBuilder(context, ProjectDatabase::class.java, name).build()
            try {
                val row = second.projects().get(p.id)!!
                assertEquals(p, ProjectJson.decode(row.snapshot))
                assertEquals(drafts, row.drafts)
            } finally {
                second.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test fun longLabelsPaginateInBothPaperFormats() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val label = "W".repeat(100)
        val p = newProject(true).let { project ->
            project.copy(
                name = "W".repeat(120),
                groups = project.groups.map { g ->
                    g.copy(
                        label = label,
                        parts = listOf(PartRow("test-long", label, 2400 * MM, 70)),
                        stock = g.stock.map {
                            it.copy(label = label)
                        }
                    )
                }
            )
        }
        val plan = Solver.solve(p, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan!!
        for (letter in listOf(false, true)) {
            val file = java.io.File.createTempFile("report-test", ".pdf", context.cacheDir)
            try {
                file.outputStream().use { Reports.pdf(context, p, plan, it, letter) }
                android.graphics.pdf.PdfRenderer(
                    android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                ).use { renderer ->
                    assertTrue(renderer.pageCount > 1)
                    renderer.openPage(0).use { page ->
                        assertEquals(if (letter) 612 else 595, page.width)
                        assertEquals(if (letter) 792 else 842, page.height)
                        val bitmap = android.graphics.Bitmap.createBitmap(
                            page.width,
                            page.height,
                            android.graphics.Bitmap.Config.ARGB_8888
                        )
                        try {
                            page.render(
                                bitmap,
                                null,
                                null,
                                android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )
                            assertTrue(bitmap.width > 0)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            } finally {
                file.delete()
            }
        }
    }

    @Test fun cutsOnEveryPdfPageRetainTheirBarReference() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val label = "W".repeat(100)
        val p = newProject(true).let { project ->
            project.copy(
                name = label,
                groups = project.groups.map { group ->
                    group.copy(
                        parts = listOf(PartRow("short-cut", label, 50 * MM, 70)),
                        stock = group.stock.map { it.copy(label = label) }
                    )
                }
            )
        }
        val plan = Solver.solve(p, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan!!
        assertEquals(1, plan.groups.single().bars.size)
        val heading = Reports.stockReference(0, p.groups.single(), p.groups.single().stock.single()) + " #1,"
        for (letter in listOf(false, true)) {
            val pages = Reports.pages(context, p, plan, letter)
            val cuts = pages.map { page ->
                val cutIndices = page.indices.filter { index -> Regex("^  \\d+\\. ").containsMatchIn(page[index]) }
                val headingIndices = page.indices.filter { page[it].startsWith(heading) }
                cutIndices.forEach { cut -> assertTrue(headingIndices.any { it < cut }) }
                headingIndices.forEach { bar -> assertTrue(bar + 1 < page.size) }
                assertTrue(page.size <= if (letter) 46 else 49)
                cutIndices.size
            }
            assertEquals(70, cuts.sum())
            assertTrue(cuts.count { it > 0 } > 1)
            val file = java.io.File.createTempFile("bar-pagination", ".pdf", context.cacheDir)
            try {
                file.outputStream().use { Reports.pdf(context, p, plan, it, letter) }
                android.graphics.pdf.PdfRenderer(
                    android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                ).use { renderer ->
                    assertEquals(pages.size, renderer.pageCount)
                    for (index in pages.indices) {
                        renderer.openPage(index).use { page ->
                            assertEquals(if (letter) 612 else 595, page.width)
                            assertEquals(if (letter) 792 else 842, page.height)
                            val bitmap = android.graphics.Bitmap.createBitmap(
                                page.width,
                                page.height,
                                android.graphics.Bitmap.Config.ARGB_8888
                            )
                            try {
                                page.render(
                                    bitmap,
                                    null,
                                    null,
                                    android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                                )
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            } finally {
                file.delete()
            }
        }
    }

    @Test fun csvAndPdfReconcile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rows = Csv.parts("label,length,quantity\n\"A, B\",2400,1\n\"=test\",1800,1\n\"A, B\",1500,1", UnitKind.MM)
        assertEquals(3, rows.rows.size)
        assertTrue(rows.errors.isEmpty())
        assertTrue(Csv.parts("label,length,quantity\nA,1,0", UnitKind.MM).errors.isNotEmpty())
        val p = newProject(true).let { it.copy(groups = it.groups.map { g -> g.copy(parts = rows.rows) }) }
        val plan = Solver.solve(p, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan!!
        val csv = Csv.plan(p, plan)
        assertTrue(csv.contains("'=test"))
        assertTrue(csv.contains("291000000"))
        val output = ByteArrayOutputStream()
        Reports.pdf(context, p, plan, output, false)
        assertTrue(output.toByteArray().take(4).toByteArray().toString(Charsets.US_ASCII) == "%PDF")
        assertTrue(runCatching { Csv.plan(p.copy(revision = p.revision + 1), plan) }.isFailure)
    }
}
