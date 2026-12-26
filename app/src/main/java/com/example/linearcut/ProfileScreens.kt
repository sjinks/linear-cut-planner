package com.example.linearcut

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.Lengths
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.UnitKind
import java.text.DecimalFormatSymbols

@Composable private fun ProfileDimensions(profile: MaterialProfile, unit: UnitKind) {
    val sep = DecimalFormatSymbols.getInstance().decimalSeparator
    val unitLabel = unit.label()
    val mmLabel = UnitKind.MM.label()
    fun dim(value: Long): String {
        val display = Lengths.display(value, unit).replace('.', sep)
        return "$display $unitLabel" +
            (if (display.startsWith("≈")) " (${Lengths.exactMm(value).replace('.',sep)} $mmLabel)" else "")
    }
    Text(profile.material, style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(
            R.string.ui_profile_dimensions,
            dim(profile.kerf),
            dim(profile.startTrim),
            dim(profile.endTrim),
            dim(profile.threshold)
        )
    )
    Text(
        stringResource(
            R.string.ui_profile_lengths,
            profile.purchaseLengths.joinToString(" · ") { dim(it) }
                .ifEmpty { stringResource(R.string.ui_profile_no_lengths) }
        )
    )
}

@Composable internal fun ColumnScope.ProfileLibrary(
    vm: PlannerModel,
    profiles: List<MaterialProfile>,
    message: String?,
    onBack: () -> Unit
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletionId by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = profiles.firstOrNull { it.id == editingId }
    val deletion = profiles.firstOrNull { it.id == deletionId }
    BackHandler(onBack = onBack)
    LazyColumn(
        Modifier.weight(1f).clipToBounds().testTag("profile-library"),
        contentPadding = PaddingValues(vertical = PageInset),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(SectionGap)) {
                StartTextAction(stringResource(R.string.ui_projects), onBack)
                SectionHeading(
                    stringResource(R.string.ui_material_profiles),
                    stringResource(R.string.ui_profile_library_info)
                )
                Button(enabled = profiles.size < MAX_PROFILES, onClick = {
                    creating = true
                }, modifier = Modifier.fillMaxWidth().testTag("create-profile")) {
                    Text(stringResource(R.string.ui_new_profile))
                }
                if (profiles.isEmpty()) Text(stringResource(R.string.ui_profile_library_empty))
                if (profiles.size >= MAX_PROFILES) Text(stringResource(R.string.ui_profile_limit))
            }
        }
        message?.let { item { MessagePanel(it) { vm.message(null) } } }
        items(profiles.asReversed(), key = { it.id }) { profile ->
            SectionCard(profile.name) {
                ProfileDimensions(profile, UnitKind.MM)
                ResponsiveActions { actionModifier ->
                    OutlinedButton(onClick = {
                        editingId = profile.id
                    }, modifier = actionModifier.testTag("edit-global-profile-" + profile.id)) {
                        Text(stringResource(R.string.ui_edit_profile))
                    }
                    TextButton(onClick = {
                        deletionId = profile.id
                    }, modifier = actionModifier) { Text(stringResource(R.string.ui_delete)) }
                }
            }
        }
    }
    if (creating || editing != null) {
        EditLibraryProfileDialog(
            editing,
            profiles,
            onDismiss = {
                creating = false
                editingId = null
            },
            onSave = { profile ->
                vm.storeProfile(profile, editing != null) {
                    creating = false
                    editingId = null
                }
            }
        )
    }
    if (deletion != null) {
        AlertDialog(
            onDismissRequest = { deletionId = null },
            title = { Text(stringResource(R.string.ui_delete_profile, deletion.name)) },
            text = { Text(stringResource(R.string.ui_delete_profile_info)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteProfile(deletion.id) { deletionId = null }
                }) { Text(stringResource(R.string.ui_delete)) }
            },
            dismissButton = { TextButton(onClick = { deletionId = null }) { Text(stringResource(R.string.ui_cancel)) } }
        )
    }
}

@Composable private fun EditLibraryProfileDialog(
    existing: MaterialProfile?,
    profiles: List<MaterialProfile>,
    onDismiss: () -> Unit,
    onSave: (MaterialProfile) -> Unit
) {
    val sep = DecimalFormatSymbols.getInstance().decimalSeparator
    fun mm(value: Long) = Lengths.exactMm(value).replace('.', sep)
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var material by rememberSaveable { mutableStateOf(existing?.material.orEmpty()) }
    var kerf by rememberSaveable { mutableStateOf(mm(existing?.kerf ?: 3 * MM)) }
    var start by rememberSaveable { mutableStateOf(mm(existing?.startTrim ?: 0L)) }
    var end by rememberSaveable { mutableStateOf(mm(existing?.endTrim ?: 0L)) }
    var tail by rememberSaveable { mutableStateOf(mm(existing?.threshold ?: 300 * MM)) }
    var lengths by rememberSaveable {
        mutableStateOf(existing?.purchaseLengths?.joinToString("\n", transform = ::mm).orEmpty())
    }
    var saving by remember { mutableStateOf(false) }
    val values = listOf(kerf, start, end, tail).map { runCatching { parseProfileMm(it) }.getOrNull() }
    val purchaseLengths = runCatching {
        lengths.lineSequence().filter { it.isNotBlank() }.map(::parseProfileMm).toList()
    }.getOrNull()
    val validLengths = validProfileLengths(purchaseLengths)
    val duplicate = profiles.any { it.id != existing?.id && it.name.equals(name.trim(), ignoreCase = true) }
    val validNames = MaterialProfile.validName(name.trim()) && MaterialProfile.validName(material.trim())
    val valid = validNames && !duplicate && values.all { it != null } && validLengths
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(if (existing == null) R.string.ui_new_profile else R.string.ui_edit_profile)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.ui_profile_edit_info))
                ProfileNameFields(name, { name = it }, material, { material = it }, duplicate)
                ProfileMmField(kerf, { kerf = it }, R.string.ui_blade_kerf, values[0] == null)
                ProfileMmField(start, { start = it }, R.string.ui_start_trim, values[1] == null)
                ProfileMmField(end, { end = it }, R.string.ui_end_trim, values[2] == null)
                ProfileMmField(tail, { tail = it }, R.string.ui_reuse_threshold, values[3] == null)
                ProfileLengthsField(lengths, { lengths = it }, validLengths)
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !saving, onClick = {
                saving = true
                onSave(
                    MaterialProfile(
                        existing?.id ?: id(),
                        name.trim(),
                        material.trim(),
                        requireNotNull(values[0]),
                        requireNotNull(values[1]),
                        requireNotNull(values[2]),
                        requireNotNull(values[3]),
                        requireNotNull(purchaseLengths)
                    )
                )
            }, modifier = Modifier.testTag("library-profile-save")) { Text(stringResource(R.string.ui_save)) }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) }
        }
    )
}

private fun validProfileLengths(lengths: List<Long>?): Boolean =
    lengths != null && lengths.size <= 200 && lengths.all { it > 0L } && lengths.distinct() == lengths

private const val PROFILE_NAME_INPUT_LIMIT = 400
private const val PROFILE_LENGTHS_INPUT_LIMIT = 6000

@Composable
private fun ProfileNameFields(
    name: String,
    onNameChanged: (String) -> Unit,
    material: String,
    onMaterialChanged: (String) -> Unit,
    duplicate: Boolean
) {
    OutlinedTextField(
        name,
        { if (it.length <= PROFILE_NAME_INPUT_LIMIT) onNameChanged(it) },
        label = { Text(stringResource(R.string.ui_profile_name)) },
        modifier = Modifier.fillMaxWidth().testTag("library-profile-name"),
        singleLine = true,
        isError = duplicate,
        supportingText = if (duplicate) {
            { Text(stringResource(R.string.ui_profile_duplicate_name)) }
        } else {
            null
        }
    )
    OutlinedTextField(
        material,
        { if (it.length <= PROFILE_NAME_INPUT_LIMIT) onMaterialChanged(it) },
        label = { Text(stringResource(R.string.ui_material_name)) },
        modifier = Modifier.fillMaxWidth().testTag("library-profile-material"),
        singleLine = true
    )
}

@Composable
private fun ProfileLengthsField(lengths: String, onChanged: (String) -> Unit, valid: Boolean) {
    OutlinedTextField(
        lengths,
        { if (it.length <= PROFILE_LENGTHS_INPUT_LIMIT) onChanged(it) },
        label = { Text(stringResource(R.string.ui_profile_purchase_mm)) },
        modifier = Modifier.fillMaxWidth().testTag("library-profile-lengths"),
        minLines = 2,
        maxLines = 4,
        isError = !valid,
        supportingText = {
            Text(stringResource(if (valid) R.string.ui_profile_purchase_hint else R.string.ui_profile_purchase_invalid))
        }
    )
}

@Composable private fun ProfileMmField(value: String, onChange: (String) -> Unit, label: Int, invalid: Boolean) {
    OutlinedTextField(
        value,
        {
            if (it.length <=
                32
            ) {
                onChange(it)
            }
        },
        label = { Text(stringResource(label) + " (" + stringResource(R.string.ui_mm) + ")") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = invalid,
        supportingText = if (invalid) {
            { Text(stringResource(R.string.ui_invalid_value)) }
        } else {
            null
        }
    )
}

@Composable internal fun SaveProfileDialog(
    group: Group,
    profiles: List<MaterialProfile>,
    unit: UnitKind,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(group.label) }
    var saving by remember { mutableStateOf(false) }
    val valid = MaterialProfile.validName(name.trim())
    val duplicate = profiles.any { it.name.equals(name.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = {
            if (!saving) onDismiss()
        },
        title = { Text(stringResource(R.string.ui_save_material_profile)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 400) name = it },
                    label = { Text(stringResource(R.string.ui_profile_name)) },
                    singleLine = true,
                    isError = !valid || duplicate,
                    supportingText = if (duplicate) {
                        { Text(stringResource(R.string.ui_profile_duplicate_name)) }
                    } else if (!valid) {
                        { Text(stringResource(R.string.ui_invalid_value)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("profile-name")
                )
                Text(stringResource(R.string.ui_profile_save_info))
                ProfileDimensions(MaterialProfile.fromGroup("preview", "Preview", group), unit)
                if (profiles.size >= MAX_PROFILES) Text(stringResource(R.string.ui_profile_limit))
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !duplicate && !saving && profiles.size < MAX_PROFILES, onClick = {
                saving =
                    true
                onSave(name)
            }, modifier = Modifier.testTag("confirm-save-profile")) { Text(stringResource(R.string.ui_save)) }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) }
        }
    )
}

@Composable internal fun ProfileChooserDialog(
    profiles: List<MaterialProfile>,
    group: Group?,
    unit: UnitKind,
    onDismiss: () -> Unit,
    onApply: (MaterialProfile) -> Unit,
    onDelete: ((MaterialProfile) -> Unit)?
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletion by remember { mutableStateOf(false) }
    var confirmation by remember { mutableStateOf(false) }
    val selected = profiles.firstOrNull { it.id == selectedId }
    if (deletion && selected != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = {
                deletion = false
            },
            title = { Text(stringResource(R.string.ui_delete_profile, selected.name)) },
            text = { Text(stringResource(R.string.ui_delete_profile_info)) },
            confirmButton = {
                TextButton(onClick = { onDelete(selected) }) { Text(stringResource(R.string.ui_delete)) }
            },
            dismissButton = { TextButton(onClick = { deletion = false }) { Text(stringResource(R.string.ui_cancel)) } }
        )
    } else if (confirmation && selected != null && group != null) {
        AlertDialog(
            onDismissRequest = {
                confirmation = false
            },
            title = { Text(stringResource(R.string.ui_confirm_profile, selected.name)) },
            text = { Text(stringResource(R.string.ui_apply_profile_info, group.label)) },
            confirmButton = {
                TextButton(onClick = {
                    onApply(selected)
                }, modifier = Modifier.testTag("apply-profile-confirmed")) {
                    Text(stringResource(R.string.ui_apply_profile))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = false }) { Text(stringResource(R.string.ui_cancel)) }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(stringResource(R.string.ui_material_profiles))
            },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(R.string.ui_profile_library_info))
                    if (profiles.isEmpty()) Text(stringResource(R.string.ui_no_profiles))
                    Column(Modifier.selectableGroup()) {
                        for (profile in profiles) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .selectable(selected = selectedId == profile.id, onClick = {
                                        selectedId = profile.id
                                    }, role = Role.RadioButton),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selectedId == profile.id, onClick = null)
                                Text(profile.name, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                    if (selected != null) {
                        HorizontalDivider()
                        ProfileDimensions(selected, unit)
                        if (onDelete !=
                            null
                        ) {
                            TextButton(onClick = {
                                deletion = true
                            }) { Text(stringResource(R.string.ui_delete_selected_profile)) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = selected != null, onClick = {
                    if (group == null) selected?.let(onApply) else confirmation = true
                }, modifier = Modifier.testTag("confirm-apply-profile")) {
                    Text(
                        stringResource(
                            if (group ==
                                null
                            ) {
                                R.string.ui_create_group_from_profile
                            } else {
                                R.string.ui_apply_profile
                            }
                        )
                    )
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
        )
    }
}
