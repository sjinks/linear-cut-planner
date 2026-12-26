@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.UnitKind

internal fun LazyListScope.projectSettings(model: PlannerModel, project: Project) {
    item("project-settings") {
        SectionCard(stringResource(R.string.ui_project_settings)) {
            Field(model, "name", project.name, stringResource(R.string.ui_project_name), {
                it.isNotBlank() &&
                    it.codePointCount(0, it.length) <= 120
            }) { value -> model.edit { it.copy(name = value) } }
        }
    }
}

internal fun LazyListScope.measurementSettings(model: PlannerModel, project: Project, state: EditorState) {
    item("measurement-settings") {
        SectionCard(stringResource(R.string.ui_measurement_settings)) {
            Text(
                stringResource(R.string.ui_input_unit, project.unit.label()),
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChoiceChip(selected = project.unit == UnitKind.MM, enabled = state.invalid.isEmpty(), onClick = {
                    model.edit { it.copy(unit = UnitKind.MM) }
                }, label = { Text(stringResource(R.string.ui_mm)) })
                ChoiceChip(
                    selected = project.unit == UnitKind.INCH,
                    enabled = state.invalid.isEmpty(),
                    onClick = {
                        model.edit { it.copy(unit = UnitKind.INCH) }
                    },
                    label = { Text(stringResource(R.string.ui_inch)) }
                )
            }
            if (project.groups.any { candidate ->
                    candidate.stock.any {
                        it.price != null ||
                            state.invalid.containsKey(it.id + "price")
                    }
                }
            ) {
                Text(
                    stringResource(R.string.ui_currency_locked, project.currency.orEmpty()),
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Field(
                    model,
                    "currency",
                    project.currency ?: "",
                    stringResource(
                        R.string.ui_currency_code
                    ),
                    { value ->
                        value.isEmpty() ||
                            runCatching {
                                java.util.Currency.getInstance(value).defaultFractionDigits >= 0
                            }.getOrDefault(false)
                    }
                ) { value -> model.edit { it.copy(currency = value.ifEmpty { null }) } }
            }
        }
    }
}

internal fun LazyListScope.materialPicker(
    project: Project,
    group: Group,
    onSelectGroup: (String) -> Unit,
    actions: @Composable () -> Unit = {}
) {
    item("material-picker") {
        SectionCard(stringResource(R.string.ui_material_groups)) {
            FlowRow(
                Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (material in project.groups) {
                    ChoiceChip(
                        selected = material.id == group.id,
                        onClick = { onSelectGroup(material.id) },
                        label = { Text(material.label) }
                    )
                }
            }
            actions()
        }
    }
}

private const val MAX_GROUPS = 20
private const val RECENT_PROFILE_COUNT = 2

@Composable
internal fun MaterialGroupActions(
    model: PlannerModel,
    project: Project,
    group: Group,
    profiles: List<MaterialProfile>,
    canApplyProfile: Boolean,
    onSelectGroup: (String) -> Unit,
    onChooseNewGroupProfile: () -> Unit
) {
    val newMaterial = stringResource(R.string.ui_new_material)
    val canAddGroup = project.groups.size < MAX_GROUPS
    ResponsiveActions { actionModifier ->
        TextButton(
            enabled = canAddGroup,
            onClick = {
                val newGroup = Group(id(), newMaterial, 0, 0, 0, 0, emptyList(), emptyList())
                model.edit { it.copy(groups = it.groups + newGroup) }
                onSelectGroup(newGroup.id)
            },
            modifier = actionModifier
        ) { Text(stringResource(R.string.ui_add_group)) }
        TextButton(
            enabled = project.groups.size > 1,
            onClick = {
                model.edit { it.copy(groups = it.groups.filterNot { candidate -> candidate.id == group.id }) }
                onSelectGroup(project.groups.first { it.id != group.id }.id)
            },
            modifier = actionModifier
        ) { Text(stringResource(R.string.ui_remove_group)) }
    }
    HorizontalDivider()
    Text(
        stringResource(R.string.ui_saved_profiles),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.semantics { heading() }
    )
    if (profiles.isEmpty()) {
        Text(stringResource(R.string.ui_no_profiles), style = MaterialTheme.typography.bodySmall)
        return
    }
    Text(stringResource(R.string.ui_add_group_profile_hint), style = MaterialTheme.typography.bodySmall)
    // Recent templates are directly accessible; all others remain in the chooser.
    val canAddFromProfile = canAddGroup && canApplyProfile
    for (profile in profiles.asReversed().take(RECENT_PROFILE_COUNT)) {
        OutlinedButton(
            enabled = canAddFromProfile,
            onClick = { model.addGroupFromProfile(profile)?.let(onSelectGroup) },
            modifier = Modifier.fillMaxWidth().testTag("new-group-profile-" + profile.id)
        ) {
            Text(stringResource(R.string.ui_add_named_profile, profile.name))
        }
    }
    if (profiles.size > RECENT_PROFILE_COUNT) {
        TextButton(
            enabled = canAddFromProfile,
            onClick = onChooseNewGroupProfile,
            modifier = Modifier.testTag("more-group-profiles")
        ) {
            Text(stringResource(R.string.ui_all_profiles))
        }
    }
}

internal fun LazyListScope.groupSettings(
    model: PlannerModel,
    project: Project,
    group: Group,
    state: EditorState,
    onChooseProfile: () -> Unit,
    onSaveProfile: () -> Unit
) {
    item("group-settings-" + group.id) {
        key(group.id, project.unit) {
            SectionCard(stringResource(R.string.ui_cut_settings)) {
                ResponsiveActions { actionModifier ->
                    OutlinedButton(
                        onClick = {
                            onChooseProfile()
                        },
                        enabled = state.invalid.isEmpty(),
                        modifier = actionModifier.testTag(
                            "apply-profile"
                        )
                    ) {
                        Text(stringResource(R.string.ui_apply_to_group))
                    }
                    TextButton(
                        onClick = {
                            onSaveProfile()
                        },
                        enabled = state.invalid.isEmpty(),
                        modifier = actionModifier.testTag(
                            "save-profile"
                        )
                    ) {
                        Text(stringResource(R.string.ui_save_profile))
                    }
                }
                Field(model, group.id + "label", group.label, stringResource(R.string.ui_group_name), {
                    it.isNotBlank() &&
                        it.codePointCount(0, it.length) <= 100
                }) { value -> model.group(group.id) { it.copy(label = value) } }
                Dimension(
                    model,
                    group.id + "kerf",
                    group.kerf,
                    project.unit,
                    stringResource(R.string.ui_blade_kerf),
                    true
                ) { value ->
                    model.group(group.id) { it.copy(kerf = value) }
                }
                Dimension(
                    model,
                    group.id + "start",
                    group.startTrim,
                    project.unit,
                    stringResource(R.string.ui_start_trim),
                    true
                ) { value ->
                    model.group(group.id) { it.copy(startTrim = value) }
                }
                Dimension(
                    model,
                    group.id + "end",
                    group.endTrim,
                    project.unit,
                    stringResource(R.string.ui_end_trim),
                    true
                ) { value ->
                    model.group(group.id) { it.copy(endTrim = value) }
                }
                Dimension(
                    model,
                    group.id + "tail",
                    group.threshold,
                    project.unit,
                    stringResource(R.string.ui_reuse_threshold),
                    true
                ) { value ->
                    model.group(group.id) { it.copy(threshold = value) }
                }
                Text(
                    stringResource(R.string.ui_each_piece_reserves_one_kerf_trims_include_their_b),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

internal fun LazyListScope.optimizationSettings(model: PlannerModel, project: Project, state: EditorState) {
    item("optimization") {
        SectionCard(stringResource(R.string.ui_optimization)) {
            Text(stringResource(R.string.ui_current_objective, state.objective.label()))
            FlowRow(
                Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChoiceChip(selected = state.objective == Objective.PURCHASE_LENGTH, onClick = {
                    model.objective(Objective.PURCHASE_LENGTH)
                }, label = { Text(stringResource(R.string.ui_purchase_length)) })
                ChoiceChip(
                    selected = state.objective == Objective.PURCHASE_COST,
                    enabled = project.groups.none { candidate ->
                        candidate.stock.any {
                            it.origin ==
                                Origin.PURCHASE &&
                                it.price == null
                        }
                    },
                    onClick = {
                        model.objective(Objective.PURCHASE_COST)
                    },
                    label = { Text(stringResource(R.string.ui_purchase_cost)) }
                )
            }
        }
    }
}
