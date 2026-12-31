package com.example.linearcut

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.example.linearcut.solver.Lengths
import com.example.linearcut.solver.UnitKind
import java.text.DecimalFormatSymbols

internal val LocalDrafts = compositionLocalOf<Map<String, String>> { emptyMap() }

@Composable internal fun Field(
    vm: PlannerModel,
    key: String,
    value: String,
    label: String,
    valid: (String) -> Boolean,
    changed: (String) -> Unit
) {
    val draft = LocalDrafts.current[key]
    var raw by remember(key, value, draft) { mutableStateOf(draft ?: value) }
    val error = draft != null
    OutlinedTextField(
        value = raw,
        onValueChange = {
            if (it.length >
                4096
            ) {
                vm.messageResource(R.string.ui_field_too_long)
            } else {
                val ok = valid(it)
                if (vm.field(key, it, ok, changed)) {
                    raw =
                        it
                }
            }
        },
        label = { Text(label) },
        isError = error,
        supportingText = if (error) {
            { Text(stringResource(R.string.ui_invalid_value)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                key.endsWith("quantity") || key.endsWith("qty") -> KeyboardType.Number
                key.endsWith("price") -> KeyboardType.Decimal
                else -> KeyboardType.Text
            }
        ),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        singleLine = true
    )
}

@Composable internal fun Dimension(
    vm: PlannerModel,
    key: String,
    value: Long,
    unit: UnitKind,
    label: String,
    zero: Boolean,
    changed: (Long) -> Unit
) {
    val display = Lengths.display(value, unit)
    val sep = DecimalFormatSymbols.getInstance().decimalSeparator
    val rendered = display.replace('.', sep)
    Field(vm, key, rendered, "$label (${unit.label()})", { v ->
        runCatching { Lengths.parse(v, unit, sep).let { zero || it > 0 } }.getOrDefault(false)
    }) { changed(Lengths.parse(it, unit, sep)) }
    if (display.startsWith(
            "≈"
        )
    ) {
        Text(
            stringResource(R.string.ui_exact_mm, Lengths.exactMm(value)),
            style = MaterialTheme.typography.bodySmall
        )
    }
}
