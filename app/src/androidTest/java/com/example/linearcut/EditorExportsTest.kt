package com.example.linearcut

import androidx.compose.runtime.mutableStateOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Solver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorExportsTest {
    @Test fun previewReadsLatestPaperPreferenceWithoutRecreatingCallback() {
        val paper = mutableStateOf(false)
        val draft = EditorExportDraft(paper.value)
        val exports = EditorExports(draft, { paper.value }, {}, {}, {})
        val project = newProject(true)
        val plan = Solver.solve(project, Mode.AVAILABLE, Objective.PURCHASE_LENGTH).plan!!

        // Change the preference after constructing the click callback, like a
        // DataStore emission before the next composition can rebuild it.
        paper.value = true
        exports.preview(project, plan)
        assertTrue(draft.preview)
        assertTrue(draft.letter)
        assertEquals(project, draft.snapshot)
        assertEquals(plan, draft.plan)

        draft.preview = false
        paper.value = false
        exports.preview(project, plan)
        assertTrue(draft.preview)
        assertFalse(draft.letter)
    }
}
