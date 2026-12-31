package com.example.linearcut

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.Project

internal class EditorExportDraft(initialLetter: Boolean) {
    var preview by mutableStateOf(false)
    var letter by mutableStateOf(initialLetter)
    var plan by mutableStateOf<Plan?>(null)
    var snapshot by mutableStateOf<Project?>(null)
}

internal class EditorExports(
    private val draft: EditorExportDraft,
    private val currentPaperLetter: () -> Boolean,
    private val launchCsv: () -> Unit,
    private val launchPdf: () -> Unit,
    private val launchBackup: () -> Unit
) {
    fun backup(project: Project) {
        draft.snapshot = project
        launchBackup()
    }

    fun csv(project: Project, plan: Plan) {
        draft.snapshot = project
        draft.plan = plan
        launchCsv()
    }

    fun preview(project: Project, plan: Plan) {
        draft.snapshot = project
        draft.plan = plan
        draft.letter = currentPaperLetter()
        draft.preview = true
    }

    @Composable
    fun ShowPreview(model: PlannerModel) {
        if (!draft.preview) return
        val snapshot = draft.snapshot ?: return
        val plan = draft.plan ?: return
        WorkshopReportDialog(
            snapshot,
            plan,
            draft.letter,
            onLetterChanged = {
                draft.letter = it
                model.setLetterPaper(it)
            },
            onDismiss = { draft.preview = false },
            onSave = {
                draft.preview = false
                launchPdf()
            }
        )
    }
}

@Composable
internal fun rememberEditorExports(model: PlannerModel): EditorExports {
    val paperLetter by model.letterPaper.collectAsStateWithLifecycle()
    val draft = remember { EditorExportDraft(paperLetter) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { model.export(it, "csv", draft.plan, draft.snapshot) }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let { model.export(it, "pdf", draft.plan, draft.snapshot, draft.letter) }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { model.export(it, "backup", null, draft.snapshot) }
    }
    return EditorExports(
        draft,
        currentPaperLetter = { paperLetter },
        launchCsv = { csv.launch("cut-plan.csv") },
        launchPdf = { pdf.launch("cut-plan.pdf") },
        launchBackup = { backup.launch("cut-project.json") }
    )
}

@Composable
private fun WorkshopReportDialog(
    snapshot: Project,
    plan: Plan,
    letter: Boolean,
    onLetterChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_workshop_report_preview)) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                PdfPreview(snapshot, plan, letter)
                Text(Reports.summary(context, snapshot, plan).joinToString("\n"))
                LabeledCheckbox(letter, onLetterChanged, stringResource(R.string.ui_letter_paper_unchecked_a4))
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.ui_save_pdf)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
    )
}
