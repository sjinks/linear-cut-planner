package com.example.linearcut

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.linearcut.solver.Project

@Composable internal fun Planner(vm: PlannerModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val stored by vm.projects.collectAsStateWithLifecycle()
    var restore by remember { mutableStateOf<Project?>(null) }
    var delete by remember { mutableStateOf<StoredProject?>(null) }
    var showProfiles by rememberSaveable { mutableStateOf(false) }
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val restorePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            it?.let { uri ->
                vm.restore(uri) { p ->
                    restore =
                        p
                }
            }
        }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = PageInset)) {
        val project = s.project
        if (project == null && showProfiles) {
            ProfileLibrary(vm, profiles, s.message, onBack = {
                showProfiles = false
                vm.message(null)
            })
        } else if (project == null) {
            HomeScreen(
                vm,
                stored,
                s.message,
                onRestore = { restorePicker.launch(arrayOf("application/json", "text/plain")) },
                onShowProfiles = { showProfiles = true },
                onDelete = { delete = it }
            )
        } else {
            key(project.id) { CompositionLocalProvider(LocalDrafts provides s.invalid) { Editor(vm, s, project) } }
        }
    }
    restore?.let { p ->
        AlertDialog(onDismissRequest = {
            restore = null
        }, title = {
            Text(stringResource(R.string.ui_restore_a_new_project))
        }, text = {
            Text(
                stringResource(
                    R.string.ui_restore_summary,
                    p.name,
                    pluralStringResource(R.plurals.ui_count_groups, p.groups.size, p.groups.size),
                    pluralStringResource(
                        R.plurals.ui_count_pieces,
                        p.groups.sumOf { g ->
                            g.parts.sumOf { it.quantity }
                        },
                        p.groups.sumOf { g -> g.parts.sumOf { it.quantity } }
                    )
                )
            )
        }, confirmButton = {
            TextButton(onClick = {
                vm.acceptRestore(p)
                restore =
                    null
            }) { Text(stringResource(R.string.ui_restore)) }
        }, dismissButton = { TextButton(onClick = { restore = null }) { Text(stringResource(R.string.ui_cancel)) } })
    }
    delete?.let { row ->
        AlertDialog(onDismissRequest = {
            delete = null
        }, title = { Text(stringResource(R.string.ui_delete_project, row.name)) }, confirmButton = {
            TextButton(onClick = {
                vm.delete(row)
                delete =
                    null
            }) { Text(stringResource(R.string.ui_delete)) }
        }, dismissButton = { TextButton(onClick = { delete = null }) { Text(stringResource(R.string.ui_cancel)) } })
    }
}

@Composable
private fun ColumnScope.HomeScreen(
    vm: PlannerModel,
    stored: List<StoredProject>,
    message: String?,
    onRestore: () -> Unit,
    onShowProfiles: () -> Unit,
    onDelete: (StoredProject) -> Unit
) {
    LazyColumn(
        Modifier.weight(1f).clipToBounds().testTag("home"),
        contentPadding = PaddingValues(vertical = PageInset),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        item {
            Text(
                stringResource(R.string.ui_linear_cut_planner),
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                stringResource(R.string.ui_home_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        message?.let { message -> item { MessagePanel(message) { vm.message(null) } } }
        item { HomeHero { vm.new(false) } }
        item {
            ResponsiveActions(equalWidth = true) { actionModifier ->
                OutlinedButton(onClick = {
                    vm.new(true)
                }, modifier = actionModifier.testTag("home-sample")) {
                    Text(stringResource(R.string.ui_sample))
                }
                OutlinedButton(onClick = {
                    onRestore()
                }, modifier = actionModifier.testTag("home-restore")) {
                    Text(stringResource(R.string.ui_restore))
                }
            }
        }
        item {
            OutlinedButton(onClick = {
                onShowProfiles()
            }, modifier = Modifier.fillMaxWidth().testTag("global-profiles")) {
                Text(stringResource(R.string.ui_material_profiles))
            }
        }
        item {
            SectionHeading(stringResource(R.string.ui_projects))
            if (stored.isEmpty()) {
                Text(
                    stringResource(R.string.ui_no_projects),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(stored, key = { it.id }) { row ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(CardInset), verticalArrangement = Arrangement.spacedBy(ActionGap)) {
                    Text(row.name, style = MaterialTheme.typography.titleLarge)
                    ResponsiveActions { actionModifier ->
                        Button(onClick = {
                            vm.open(row)
                        }, modifier = actionModifier) { Text(stringResource(R.string.ui_open)) }
                        TextButton(onClick = {
                            vm.duplicate(row)
                        }, modifier = actionModifier) { Text(stringResource(R.string.ui_duplicate)) }
                        TextButton(onClick = {
                            onDelete(row)
                        }, modifier = actionModifier) { Text(stringResource(R.string.ui_delete)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHero(onNewProject: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            Modifier.fillMaxWidth().padding(CardInset),
            verticalArrangement = Arrangement.spacedBy(SectionGap)
        ) {
            Text(stringResource(R.string.ui_home_hero), style = MaterialTheme.typography.headlineSmall)
            val colors = MaterialTheme.colorScheme
            Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                val gap = 3.dp.toPx()
                val widths = listOf(.38f, .27f, .24f, .11f)
                var x = 0f
                for ((index, fraction) in widths.withIndex()) {
                    val width = size.width * fraction
                    drawRect(
                        if (index == widths.lastIndex) colors.tertiary else colors.primary,
                        Offset(x, 0f),
                        Size((width - gap).coerceAtLeast(0f), size.height)
                    )
                    x += width
                }
            }
            Text(stringResource(R.string.ui_home_explanation), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onNewProject, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ui_new_project))
            }
        }
    }
}
