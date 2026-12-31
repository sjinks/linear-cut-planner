@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.linearcut.solver.Lengths
import com.example.linearcut.solver.PartImport
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.UnitKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ImportRequest(
    val text: String,
    val delimiter: Char,
    val header: Boolean,
    val label: String,
    val length: String,
    val quantity: String,
    val decimalSeparator: Char
)

private const val MAX_IMPORT_BYTES = 1024 * 1024
private const val MAX_COLUMN_CHARS = 3

private class ImportDraft {
    var text by mutableStateOf("label,length,quantity\n")
    var parsed by mutableStateOf<PartImport.Preview?>(null)
    var delimiter by mutableStateOf(',')
    var decimalSeparator by mutableStateOf('.')
    var header by mutableStateOf(true)
    var labelColumn by mutableStateOf("1")
    var lengthColumn by mutableStateOf("2")
    var quantityColumn by mutableStateOf("3")
    var request by mutableStateOf<ImportRequest?>(null)
    var parsing by mutableStateOf(false)
    var editEpoch by mutableIntStateOf(0)

    fun reset() {
        editEpoch++
        request = null
        parsed = null
        parsing = false
    }

    fun beginPreview() {
        editEpoch++
        parsed = null
        parsing = true
        request = ImportRequest(text, delimiter, header, labelColumn, lengthColumn, quantityColumn, decimalSeparator)
    }
}

private fun parseImport(input: ImportRequest, unit: UnitKind): PartImport.Preview = runCatching {
    Csv.parts(
        input.text,
        unit,
        input.delimiter,
        PartImport.Mapping(
            input.label.takeIf { it.isNotBlank() }?.toInt()?.minus(1),
            input.length.toInt() - 1,
            input.quantity.toInt() - 1
        ),
        input.header,
        input.decimalSeparator
    )
}.getOrElse { PartImport.Preview(emptyList(), listOf(it.message ?: "Malformed CSV")) }

@Composable
internal fun ImportDialog(
    unit: UnitKind,
    remainingPieces: Int,
    onDismiss: () -> Unit,
    onCommit: (List<PartRow>) -> Unit
) {
    val draft = remember { ImportDraft() }
    LaunchedEffect(draft.request) {
        val input = draft.request ?: return@LaunchedEffect
        val result = withContext(Dispatchers.Default) { parseImport(input, unit) }
        if (draft.request == input) {
            draft.parsed = result
            draft.parsing = false
            draft.request = null
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            draft.reset()
            val readEpoch = draft.editEpoch
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val bytes = input.readBounded(MAX_IMPORT_BYTES)
                            require(bytes.size <= MAX_IMPORT_BYTES)
                            bytes.strictUtf8()
                        } ?: error("Cannot open file")
                    }
                }.onSuccess { value ->
                    if (draft.editEpoch == readEpoch) {
                        draft.reset()
                        draft.text = value
                    }
                }.onFailure { error ->
                    if (draft.editEpoch == readEpoch) {
                        draft.parsed = PartImport.Preview(emptyList(), listOf(error.message ?: "Read failed"))
                    }
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_import_parts, unit.label())) },
        text = {
            LazyColumn(
                Modifier.heightIn(max = 480.dp).testTag("csv-import-list"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    ImportOptions(draft) { picker.launch(arrayOf("text/*", "application/octet-stream")) }
                }
                draft.parsed?.let { importPreview(it, unit, remainingPieces) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = draft.parsed?.let {
                    it.errors.isEmpty() && it.rows.isNotEmpty() &&
                        it.rows.sumOf { row -> row.quantity } <= remainingPieces
                } == true,
                onClick = { onCommit(draft.parsed!!.rows) }
            ) { Text(stringResource(R.string.ui_import)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
    )
}

@Composable
private fun ImportOptions(draft: ImportDraft, onChooseFile: () -> Unit) {
    TextButton(onClick = onChooseFile) { Text(stringResource(R.string.ui_choose_a_file)) }
    Text(stringResource(R.string.ui_delimiter), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in listOf(
            ',' to R.string.ui_delimiter_comma,
            ';' to R.string.ui_delimiter_semicolon,
            '\t' to R.string.ui_delimiter_tab
        )) {
            ChoiceChip(
                selected = draft.delimiter == value,
                onClick = {
                    draft.delimiter = value
                    draft.reset()
                },
                label = { Text(stringResource(label)) }
            )
        }
    }
    Text(stringResource(R.string.ui_decimal_separator), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in listOf(
            '.' to R.string.ui_decimal_dot,
            ',' to R.string.ui_decimal_comma
        )) {
            ChoiceChip(
                selected = draft.decimalSeparator == value,
                onClick = {
                    draft.decimalSeparator = value
                    draft.reset()
                },
                label = { Text(stringResource(label)) }
            )
        }
    }
    OutlinedTextField(
        value = draft.text,
        onValueChange = {
            if (it.length <= MAX_IMPORT_BYTES) {
                draft.text = it
                draft.reset()
            }
        },
        label = { Text(stringResource(R.string.ui_paste_label_length_quantity)) },
        maxLines = 6
    )
    LabeledCheckbox(draft.header, {
        draft.header = it
        draft.reset()
    }, stringResource(R.string.ui_first_row_header))
    Text(stringResource(R.string.ui_mapping_help))
    ImportColumnField(draft.labelColumn, R.string.ui_label_column) {
        draft.labelColumn = it
        draft.reset()
    }
    ImportColumnField(draft.lengthColumn, R.string.ui_length_column) {
        draft.lengthColumn = it
        draft.reset()
    }
    ImportColumnField(draft.quantityColumn, R.string.ui_quantity_column) {
        draft.quantityColumn = it
        draft.reset()
    }
    Button(enabled = !draft.parsing, onClick = draft::beginPreview) { Text(stringResource(R.string.ui_preview)) }
    if (draft.parsing) LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
private fun ImportColumnField(value: String, label: Int, onChanged: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChanged(it.take(MAX_COLUMN_CHARS)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

private fun LazyListScope.importPreview(result: PartImport.Preview, unit: UnitKind, remainingPieces: Int) {
    val pieceCount = result.rows.sumOf { it.quantity }
    item {
        Text(
            stringResource(
                R.string.ui_import_count,
                pluralStringResource(R.plurals.ui_count_rows, result.rows.size, result.rows.size),
                pluralStringResource(R.plurals.ui_count_pieces, pieceCount, pieceCount)
            )
        )
        if (pieceCount > remainingPieces) {
            Text(
                pluralStringResource(R.plurals.ui_import_remaining, remainingPieces, remainingPieces),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
    items(result.errors) { Text(it, color = MaterialTheme.colorScheme.error) }
    items(result.rows, key = { it.id }) { Text("${it.label}: ${Lengths.display(it.length, unit)} × ${it.quantity}") }
}
