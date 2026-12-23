package com.example.linearcut

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.linearcut.solver.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class IntegrationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun offlineSampleFlow() {
        compose.onNodeWithText("Sample").performClick()
        compose.onNodeWithTag("section-SETUP").assertIsSelected()
        compose.onNodeWithText("Project details").assertIsDisplayed()
        compose.onNodeWithTag("section-PARTS").performClick()
        compose.onNodeWithTag("section-PARTS").assertIsSelected()
        compose.onNodeWithTag("section-STOCK").performClick()
        compose.onNodeWithTag("section-STOCK").assertIsSelected()
        // Calculate remains visible in every input section. Success opens results
        // without an extra scroll or navigation gesture.
        compose.onNodeWithTag("calculate").assertIsDisplayed().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Proven optimal").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("section-RESULTS").assertIsSelected()
        compose.onNodeWithText("Proven optimal").assertIsDisplayed()
        compose.onNodeWithText("Calculation finished").assertIsDisplayed()
        compose.onNodeWithTag("editor").performScrollToNode(hasText("PDF preview"))
        compose.onNodeWithText("PDF preview").performClick()
        compose.onNodeWithText("Workshop report preview").assertIsDisplayed()
    }

    @Test fun emptyProjectHasVisibleValidationFeedback() {
        compose.onNodeWithText("New project").performClick()
        compose.onNodeWithTag("calculate").assertIsDisplayed().performClick()
        compose.onNodeWithTag("section-SETUP").assertIsSelected()
        compose.onNodeWithText("Dismiss").assertIsDisplayed()
    }

    @Test fun ukrainianResourcesAreAvailable() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val config=android.content.res.Configuration(context.resources.configuration)
        config.setLocale(java.util.Locale.forLanguageTag("uk"))
        val localized=context.createConfigurationContext(config)
        assertEquals("Розрахувати",localized.getString(R.string.ui_calculate))
        assertEquals("2 деталі",localized.resources.getQuantityString(R.plurals.ui_count_pieces,2,2))
        assertEquals("5 деталей",localized.resources.getQuantityString(R.plurals.ui_count_pieces,5,5))
        val p=newProject(true)
        val plan=Solver.solve(p,Mode.AVAILABLE,Objective.PURCHASE_LENGTH).plan!!
        val report=Reports.summary(localized,p,plan)
        assertTrue(report.any{it.contains("291 мм")})
        assertTrue(report.contains("Доведено оптимальний"))
        val output=ByteArrayOutputStream()
        Reports.pdf(localized,p,plan,output,false)
        assertTrue(output.size()>0)
    }

    @Test fun roomSnapshotRestoresAndRejectsInvalidBackup() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,ProjectDatabase::class.java).build()
        try {
            val p=newProject(true)
            db.projects().put(StoredProject(p.id,p.name,1,ProjectJson.encode(p)))
            val persisted=db.projects().get(p.id)!!
            assertEquals(p,ProjectJson.decode(persisted.snapshot))
            val restored=ProjectJson.decode(persisted.snapshot,true)
            assertNotEquals(p.id,restored.id)
            assertEquals(p.groups,restored.groups)
            val empty=newProject(false)
            assertEquals(empty.groups,ProjectJson.decode(ProjectJson.encode(empty),true).groups)
            assertTrue(runCatching { ProjectJson.decode(persisted.snapshot.replace("\"schema\":1","\"schema\":2"),true) }.isFailure)
            assertNotNull(db.projects().get(p.id))
        } finally { db.close() }
    }

    @Test fun persistedDraftSurvivesDatabaseReopen() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="test-"+java.util.UUID.randomUUID()+".db"
        val p=newProject(true).copy(revision=12)
        val drafts=org.json.JSONObject(mapOf(p.groups.first().parts.first().id+"length" to "12,")).toString()
        try {
            val first=Room.databaseBuilder(context,ProjectDatabase::class.java,name).build()
            try { first.projects().put(StoredProject(p.id,p.name,1,ProjectJson.encode(p),drafts)) }
            finally { first.close() }
            val second=Room.databaseBuilder(context,ProjectDatabase::class.java,name).build()
            try {
                val row=second.projects().get(p.id)!!
                assertEquals(p,ProjectJson.decode(row.snapshot))
                assertEquals(drafts,row.drafts)
            } finally { second.close() }
        } finally { context.deleteDatabase(name) }
        Unit
    }

    @Test fun longLabelsPaginateInBothPaperFormats() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val label="W".repeat(100)
        val p=newProject(true).let { project ->
            project.copy(name="W".repeat(120),groups=project.groups.map { g ->
                g.copy(label=label,parts=listOf(PartRow("test-long",label,2400*MM,70)),stock=g.stock.map{it.copy(label=label)})
            })
        }
        val plan=Solver.solve(p,Mode.AVAILABLE,Objective.PURCHASE_LENGTH).plan!!
        for(letter in listOf(false,true)) {
            val file=java.io.File.createTempFile("report-test",".pdf",context.cacheDir)
            try {
                file.outputStream().use { Reports.pdf(context,p,plan,it,letter) }
                android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(file,android.os.ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
                    assertTrue(renderer.pageCount>1)
                    renderer.openPage(0).use { page ->
                        assertEquals(if(letter)612 else 595,page.width)
                        assertEquals(if(letter)792 else 842,page.height)
                        val bitmap=android.graphics.Bitmap.createBitmap(page.width,page.height,android.graphics.Bitmap.Config.ARGB_8888)
                        try { page.render(bitmap,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);assertTrue(bitmap.width>0) }
                        finally { bitmap.recycle() }
                    }
                }
            } finally { file.delete() }
        }
    }

    @Test fun csvAndPdfReconcile() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val rows=Csv.parts("label,length,quantity\n\"A, B\",2400,1\n\"=test\",1800,1\n\"A, B\",1500,1",UnitKind.MM)
        assertEquals(3,rows.rows.size);assertTrue(rows.errors.isEmpty())
        assertTrue(Csv.parts("label,length,quantity\nA,1,0",UnitKind.MM).errors.isNotEmpty())
        val p=newProject(true).let { it.copy(groups=it.groups.map{g->g.copy(parts=rows.rows)}) }
        val plan=Solver.solve(p,Mode.AVAILABLE,Objective.PURCHASE_LENGTH).plan!!
        val csv=Csv.plan(p,plan)
        assertTrue(csv.contains("'=test"))
        assertTrue(csv.contains("291000000"))
        val output=ByteArrayOutputStream()
        Reports.pdf(context,p,plan,output,false)
        assertTrue(output.toByteArray().take(4).toByteArray().toString(Charsets.US_ASCII)=="%PDF")
        assertTrue(runCatching{Csv.plan(p.copy(revision=p.revision+1),plan)}.isFailure)
    }
}
