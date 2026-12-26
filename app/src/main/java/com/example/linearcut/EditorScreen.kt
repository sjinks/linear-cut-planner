package com.example.linearcut

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.Project

private class EditorDialogs {
    var saveProfile by mutableStateOf(false)
    var chooseProfile by mutableStateOf(false)
    var chooseNewGroupProfile by mutableStateOf(false)
    var importParts by mutableStateOf(false)
}

@Composable
internal fun ColumnScope.Editor(model: PlannerModel, state: EditorState, project: Project) {
    var groupId by rememberSaveable { mutableStateOf(project.groups.first().id) }
    var section by rememberSaveable { mutableStateOf(EditorSection.SETUP) }
    val dialogs = remember { EditorDialogs() }
    val profiles by model.profiles.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val exports = rememberEditorExports(model)
    val group = project.groups.firstOrNull { it.id == groupId } ?: project.groups.first()
    BackHandler {
        if (section.ordinal > 0) section = EditorSection.entries[section.ordinal - 1] else model.close()
    }
    val unitLabel = project.unit.label()
    val pieceCount = project.groups.sumOf { group -> group.parts.sumOf { it.quantity } }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    if (!keyboardVisible) {
        StepNavigation(section) { section = it }
    }
    // Clip the scroll viewport itself, not just its items: off-screen
    // controls must never occlude the fixed navigation or action footer.
    key(section) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            LazyColumn(
                Modifier.fillMaxSize().clipToBounds().testTag("editor"),
                contentPadding = PaddingValues(vertical = SectionGap),
                verticalArrangement = Arrangement.spacedBy(SectionGap)
            ) {
                item("project-header") {
                    ProjectHeader(model, state, project) { exports.backup(project) }
                }
                if (section == EditorSection.SETUP) {
                    projectSettings(model, project)
                    measurementSettings(model, project, state)
                }
                if (section != EditorSection.RESULTS) {
                    materialPicker(project, group, onSelectGroup = { groupId = it }) {
                        if (section == EditorSection.SETUP) {
                            MaterialGroupActions(
                                model,
                                project,
                                group,
                                profiles,
                                state.invalid.isEmpty(),
                                onSelectGroup = { groupId = it },
                                onChooseNewGroupProfile = { dialogs.chooseNewGroupProfile = true }
                            )
                        }
                    }
                }
                when (section) {
                    EditorSection.SETUP -> {
                        groupSettings(
                            model,
                            project,
                            group,
                            state,
                            onChooseProfile = { dialogs.chooseProfile = true },
                            onSaveProfile = { dialogs.saveProfile = true }
                        )
                        optimizationSettings(model, project, state)
                    }

                    EditorSection.PARTS -> partsSection(model, project, group) { dialogs.importParts = true }

                    EditorSection.STOCK -> stockSection(model, project, group, state)

                    EditorSection.RESULTS -> resultsSection(
                        state,
                        project,
                        selected,
                        unitLabel,
                        onSelected = { selected = it },
                        onPreview = { plan -> exports.preview(project, plan) },
                        onCsv = { plan -> exports.csv(project, plan) }
                    )
                }
            }
        }
    }
    if (!keyboardVisible) {
        EditorFooter(
            model,
            state,
            section,
            pieceCount,
            onNavigate = { section = it },
            onCalculate = {
                if (model.calculate()) {
                    selected = 0
                    section = EditorSection.RESULTS
                }
            }
        )
    }
    EditorInputDialogs(model, project, group, profiles, dialogs, pieceCount) { groupId = it }
    exports.ShowPreview(model)
}

@Composable
private fun ProjectHeader(model: PlannerModel, state: EditorState, project: Project, onBackup: () -> Unit) {
    ResponsiveActions { actionModifier ->
        TextButton(onClick = { model.close() }, modifier = actionModifier) {
            Text(stringResource(R.string.ui_projects))
        }
        TextButton(enabled = state.invalid.isEmpty(), onClick = onBackup, modifier = actionModifier) {
            Text(stringResource(R.string.ui_project_backup))
        }
    }
    Text(project.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
}

private const val MAX_IMPORT_PIECES = 500

@Composable
private fun EditorInputDialogs(
    model: PlannerModel,
    project: Project,
    group: Group,
    profiles: List<MaterialProfile>,
    dialogs: EditorDialogs,
    pieceCount: Int,
    onSelectGroup: (String) -> Unit
) {
    if (dialogs.saveProfile) {
        SaveProfileDialog(
            group,
            profiles,
            project.unit,
            onDismiss = { dialogs.saveProfile = false },
            onSave = { name -> model.saveProfile(group.id, name) { dialogs.saveProfile = false } }
        )
    }
    if (dialogs.chooseProfile) {
        ProfileChooserDialog(
            profiles,
            group,
            project.unit,
            onDismiss = { dialogs.chooseProfile = false },
            onApply = { profile ->
                model.applyProfile(group.id, profile)
                dialogs.chooseProfile = false
            },
            onDelete = { profile -> model.deleteProfile(profile.id) { dialogs.chooseProfile = false } }
        )
    }
    if (dialogs.chooseNewGroupProfile) {
        ProfileChooserDialog(
            profiles,
            null,
            project.unit,
            onDismiss = { dialogs.chooseNewGroupProfile = false },
            onApply = { profile ->
                model.addGroupFromProfile(profile)?.let(onSelectGroup)
                dialogs.chooseNewGroupProfile = false
            },
            onDelete = null
        )
    }
    if (dialogs.importParts) {
        ImportDialog(
            project.unit,
            MAX_IMPORT_PIECES - pieceCount,
            onDismiss = { dialogs.importParts = false },
            onCommit = { rows ->
                if (pieceCount + rows.sumOf { it.quantity } <= MAX_IMPORT_PIECES) {
                    model.group(group.id) { it.copy(parts = it.parts + rows) }
                    dialogs.importParts = false
                } else {
                    model.messageResource(R.string.ui_max_pieces)
                }
            }
        )
    }
}

@Composable
private fun EditorFooter(
    vm: PlannerModel,
    s: EditorState,
    section: EditorSection,
    pieceCount: Int,
    onNavigate: (EditorSection) -> Unit,
    onCalculate: () -> Unit
) {
    HorizontalDivider()
    Column(
        Modifier.zIndex(1f).padding(vertical = 8.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        s.message?.let { MessagePanel(it) { vm.message(null) } }
        if (s.invalid.isNotEmpty()) {
            Text(
                pluralStringResource(R.plurals.ui_invalid_draft_count, s.invalid.size, s.invalid.size),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Text(
                if (s.running) {
                    stringResource(R.string.ui_calculating)
                } else if (s.results.isNotEmpty()) {
                    stringResource(R.string.ui_calculation_finished)
                } else {
                    pluralStringResource(R.plurals.ui_count_pieces, pieceCount, pieceCount)
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics {
                    liveRegion =
                        LiveRegionMode.Polite
                }
            )
        }
        if (s.running) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(onClick = {
                vm.cancel()
                vm.messageResource(R.string.ui_status_cancelled)
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ui_cancel)) }
        } else if (section == EditorSection.SETUP || section == EditorSection.PARTS) {
            val destination = EditorSection.entries[section.ordinal + 1]
            Button(onClick = { onNavigate(destination) }, modifier = Modifier.fillMaxWidth().testTag("next")) {
                Text(stringResource(R.string.ui_next_section, stringResource(destination.title)))
            }
        } else {
            Button(
                enabled = s.invalid.isEmpty(),
                modifier = Modifier.fillMaxWidth().testTag(
                    "calculate"
                ),
                onClick = {
                    onCalculate()
                }
            ) {
                Text(stringResource(if (s.results.isNotEmpty()) R.string.ui_recalculate else R.string.ui_calculate))
            }
        }
    }
}

/** Named tabs retain direct section access alongside the guided footer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepNavigation(current: EditorSection, onNavigate: (EditorSection) -> Unit) {
    val labels = listOf(
        stringResource(R.string.ui_nav_setup),
        stringResource(R.string.ui_parts),
        stringResource(R.string.ui_stock),
        stringResource(R.string.ui_nav_plan)
    )
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val minWidth = with(density) {
        labels.maxOf { label ->
            measurer.measure(AnnotatedString(label), style = style, softWrap = false, maxLines = 1).size.width.toDp()
        } + 12.dp
    }.coerceAtLeast(48.dp)
    val tabs: @Composable () -> Unit = {
        EditorSection.entries.forEachIndexed { index, step ->
            Tab(
                selected = current == step,
                onClick = { onNavigate(step) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("section-" + step.name),
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Text(labels[index], style = style, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
            }
        }
    }
    BoxWithConstraints(Modifier.zIndex(1f).fillMaxWidth().testTag("section-navigation")) {
        if (minWidth * labels.size <= maxWidth) {
            TabRow(
                selectedTabIndex = current.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                tabs = tabs
            )
        } else {
            // Material scrollable tabs reveal the selected destination, including
            // when Next or Calculate moves to it at large system font sizes.
            ScrollableTabRow(
                selectedTabIndex = current.ordinal,
                edgePadding = 0.dp,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                tabs = tabs
            )
        }
    }
}
