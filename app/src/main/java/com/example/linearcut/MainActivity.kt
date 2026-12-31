@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.linearcut.solver.Bar
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.INCH
import com.example.linearcut.solver.InputValidator
import com.example.linearcut.solver.Lengths
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Money
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Outcome
import com.example.linearcut.solver.PartImport
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.Result
import com.example.linearcut.solver.Solver
import com.example.linearcut.solver.StockRow
import com.example.linearcut.solver.Tail
import com.example.linearcut.solver.UnitKind
import java.text.DecimalFormatSymbols
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = if (dark) PlannerDark else PlannerLight) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Planner(viewModel())
                }
            }
        }
    }
}

private val PlannerLight = lightColorScheme(
    primary = Color(
        0xFF00685E
    ),
    onPrimary = Color.White, primaryContainer = Color(0xFFBCEDE3), onPrimaryContainer = Color(0xFF002D27),
    secondary = Color(
        0xFF415F5D
    ),
    onSecondary = Color.White, secondaryContainer = Color(0xFFD7E9E6), onSecondaryContainer = Color(0xFF163331),
    tertiary = Color(
        0xFF79562B
    ),
    onTertiary = Color.White, tertiaryContainer = Color(0xFFFFDDB2), onTertiaryContainer = Color(0xFF2D1600),
    background = Color(
        0xFFF3F6F5
    ),
    onBackground = Color(0xFF172725), surface = Color.White, onSurface = Color(0xFF172725),
    surfaceVariant = Color(
        0xFFE0E9E6
    ),
    onSurfaceVariant = Color(0xFF354B47), outline = Color(0xFF687D77), outlineVariant = Color(0xFF687D77)
)
private val PlannerDark = darkColorScheme(
    primary = Color(
        0xFF83D6C6
    ),
    onPrimary = Color(0xFF00382F), primaryContainer = Color(0xFF005047), onPrimaryContainer = Color(0xFFBCEDE3),
    secondary = Color(0xFFB5CDC8), secondaryContainer = Color(0xFF304C48), onSecondaryContainer = Color(0xFFD7E9E6),
    tertiary = Color(
        0xFFEFC18B
    ),
    onTertiary = Color(0xFF432C10), tertiaryContainer = Color(0xFF5F431F), onTertiaryContainer = Color(0xFFFFDDB2),
    background = Color(
        0xFF101D1B
    ),
    onBackground = Color(0xFFDEEBE6), surface = Color(0xFF192926), onSurface = Color(0xFFDEEBE6),
    surfaceVariant = Color(
        0xFF354B47
    ),
    onSurfaceVariant = Color(0xFFCFDCD6), outline = Color(0xFF8BA29A), outlineVariant = Color(0xFF8BA29A)
)

data class EditorState(
    val project: Project? = null,
    val running: Boolean = false,
    val results: List<Result> = emptyList(),
    val message: String? = null,
    val objective: Objective = Objective.PURCHASE_LENGTH,
    val invalid: Map<String, String> = emptyMap()
)

private val Context.plannerPreferences by preferencesDataStore("planner_preferences")
private val letterKey = booleanPreferencesKey("letter_paper")
private val profileKey = stringPreferencesKey("material_profiles_v1")
private val LocalDrafts = compositionLocalOf<Map<String, String>> { emptyMap() }

class PlannerModel(app: Application) : AndroidViewModel(app) {
    private val db = ProjectDatabase.open(app)
    private val dao = db.projects()
    private val preferences = app.plannerPreferences
    val letterPaper = preferences.data.map {
        it[letterKey] ?: false
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    fun setLetterPaper(letter: Boolean) {
        viewModelScope.launch { preferences.edit { it[letterKey] = letter } }
    }
    internal val profiles = preferences.data.map { prefs ->
        prefs[profileKey]?.let(MaterialProfileJson::decode) ?: emptyList()
    }.catch { e ->
        if (e is CancellationException) throw e
        messageResource(R.string.ui_profile_storage_error)
        emit(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    internal fun saveProfile(gid: String, name: String, onComplete: () -> Unit) {
        val current = _state.value
        val group = current.project?.groups?.firstOrNull { it.id == gid } ?: return
        if (current.invalid.isNotEmpty() || !MaterialProfile.validName(name.trim())) {
            messageResource(R.string.ui_correct_invalid)
            onComplete()
            return
        }
        storeProfile(MaterialProfile.fromGroup(id(), name, group), false, onComplete)
    }

    internal fun storeProfile(profile: MaterialProfile, replaceExisting: Boolean, onComplete: () -> Unit) {
        if (!profile.valid()) {
            messageResource(R.string.ui_correct_invalid)
            onComplete()
            return
        }
        viewModelScope.launch {
            try {
                var failure: Int? = null
                preferences.edit { prefs ->
                    val library = prefs[profileKey]?.let(MaterialProfileJson::decode) ?: emptyList()
                    when {
                        replaceExisting && library.none { it.id == profile.id } ->
                            failure =
                                R.string.ui_profile_storage_error

                        !replaceExisting && library.size >= MAX_PROFILES -> failure = R.string.ui_profile_limit

                        library.any {
                            it.id != profile.id && it.name.equals(profile.name, ignoreCase = true)
                        } ->
                            failure =
                                R.string.ui_profile_duplicate_name

                        else -> prefs[profileKey] = MaterialProfileJson.encode(
                            if (replaceExisting) {
                                library.map {
                                    if (it.id ==
                                        profile.id
                                    ) {
                                        profile
                                    } else {
                                        it
                                    }
                                }
                            } else {
                                library + profile
                            }
                        )
                    }
                }
                messageResource(failure ?: R.string.ui_profile_saved)
            } catch (
                e: CancellationException
            ) {
                throw e
            } catch (e: Exception) {
                messageResource(R.string.ui_profile_storage_error)
            }
            onComplete()
        }
    }

    internal fun deleteProfile(profileId: String, onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                preferences.edit { prefs ->
                    val library = prefs[profileKey]?.let(MaterialProfileJson::decode) ?: emptyList()
                    prefs[profileKey] = MaterialProfileJson.encode(library.filterNot { it.id == profileId })
                }
                messageResource(R.string.ui_profile_deleted)
            } catch (
                e: CancellationException
            ) {
                throw e
            } catch (e: Exception) {
                messageResource(R.string.ui_profile_storage_error)
            }
            onComplete()
        }
    }

    internal fun applyProfile(gid: String, profile: MaterialProfile): Boolean {
        val current = _state.value
        val project = current.project ?: return false
        if (current.invalid.isNotEmpty()) {
            messageResource(R.string.ui_correct_invalid)
            return false
        }
        val existing = project.groups.firstOrNull { it.id == gid } ?: return false
        val updated = existing.let { profile.applyTo(it, ::id) }
        val candidate = project.copy(groups = project.groups.map { if (it.id == gid) updated else it })
        if (InputValidator.structuralError(candidate) !=
            null
        ) {
            messageResource(R.string.ui_profile_stock_limit)
            return false
        }
        // edit() invalidates stale calculations and saves the whole project atomically.
        edit { candidate }
        messageResource(R.string.ui_profile_applied)
        return true
    }

    internal fun addGroupFromProfile(profile: MaterialProfile): String? {
        val current = _state.value
        val project = current.project ?: return null
        if (current.invalid.isNotEmpty()) {
            messageResource(R.string.ui_correct_invalid)
            return null
        }
        if (project.groups.size >= 20) {
            messageResource(R.string.ui_group_limit)
            return null
        }
        val group = profile.newGroup(::id)
        val candidate = project.copy(groups = project.groups + group)
        if (InputValidator.structuralError(candidate) !=
            null
        ) {
            messageResource(R.string.ui_profile_stock_limit)
            return null
        }
        edit { candidate }
        messageResource(R.string.ui_profile_group_created)
        return group.id
    }

    private data class PendingProject(val project: Project, val drafts: Map<String, String>, val modified: Long)

    // Coalesce rapid edits per project; serialization and disk writes stay off the UI thread.
    private val writes = Channel<String>(Channel.UNLIMITED)
    private val queued = mutableSetOf<String>()
    private val pending = mutableMapOf<String, PendingProject?>()
    val projects = dao.all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _state = MutableStateFlow(EditorState())
    val state = _state.asStateFlow()
    private var calculation: Job? = null
    private val epoch = CalculationEpoch()
    init {
        viewModelScope.launch {
            for (projectId in writes) {
                queued.remove(projectId)
                val snapshot = pending[projectId]
                try {
                    withContext(Dispatchers.IO) {
                        if (snapshot == null) {
                            dao.delete(projectId)
                        } else {
                            dao.put(
                                StoredProject(
                                    projectId,
                                    snapshot.project.name,
                                    snapshot.modified,
                                    ProjectJson.encode(snapshot.project),
                                    JSONObject(snapshot.drafts).toString()
                                )
                            )
                        }
                    }
                } catch (
                    e: CancellationException
                ) {
                    throw e
                } catch (e: Exception) {
                    message(e.message ?: "Storage error")
                }
            }
        }
    }
    private fun enqueue(projectId: String) {
        if (queued.add(projectId)) writes.trySend(projectId)
    }
    private fun save(p: Project, drafts: Map<String, String> = _state.value.invalid) {
        pending[p.id] = PendingProject(p, drafts, System.currentTimeMillis())
        enqueue(p.id)
    }
    private suspend fun load(row: StoredProject): PendingProject? {
        if (pending.containsKey(row.id)) return pending[row.id]
        return withContext(Dispatchers.IO) {
            val p = ProjectJson.decode(row.snapshot)
            val drafts = JSONObject(row.drafts)
            PendingProject(p, drafts.keys().asSequence().associateWith { drafts.getString(it) }, row.modified)
        }
    }
    fun messageResource(resource: Int) {
        message(getApplication<Application>().getString(resource))
    }
    fun message(text: String?) {
        _state.update { it.copy(message = text) }
    }
    fun open(row: StoredProject) {
        cancel()
        val ticket = epoch.ticket()
        viewModelScope.launch {
            try {
                val latest = load(row) ?: return@launch
                if (epoch.current(ticket) && _state.value.project == null) {
                    _state.value = EditorState(project = latest.project, invalid = latest.drafts)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.message)
            }
        }
    }
    fun new(sample: Boolean) {
        cancel()
        val context = getApplication<Application>()
        val base = newProject(sample)
        val p = base.copy(
            name = context.getString(if (sample) R.string.ui_sample_project_name else R.string.ui_untitled_project),
            groups = base.groups.map { g ->
                g.copy(
                    label = context.getString(if (sample) R.string.ui_default_material else R.string.ui_new_material),
                    stock = g.stock.map { it.copy(label = context.getString(R.string.ui_sample_bar)) }
                )
            }
        )
        _state.value = EditorState(project = p)
        save(p)
    }
    fun close() {
        cancel()
        _state.value = EditorState()
    }
    fun duplicate(row: StoredProject) {
        viewModelScope.launch {
            try {
                val latest = load(row) ?: return@launch
                val original = latest.project
                val name = getApplication<Application>().getString(
                    R.string.ui_copy_name,
                    original.name.codePoints().limit(105).toArray().let {
                        String(it, 0, it.size)
                    }
                )
                save(original.copy(id = id(), name = name, revision = 0), latest.drafts - "name")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.message)
            }
        }
    }
    fun delete(row: StoredProject) {
        pending[row.id] = null
        enqueue(row.id)
        cancel()
    }
    fun field(key: String, value: String, valid: Boolean, changed: (String) -> Unit): Boolean {
        if (!valid) {
            val bytes = JSONObject(_state.value.invalid + (key to value)).toString().toByteArray(Charsets.UTF_8).size
            if (bytes > 512 * 1024) {
                messageResource(R.string.ui_draft_too_large)
                return false
            }
            invalid(key, value)
            return true
        }
        val before = _state.value
        if (key in before.invalid) _state.update { it.copy(invalid = it.invalid - key) }
        changed(value)
        if (key in before.invalid && _state.value.project == before.project) before.project?.let { save(it) }
        return true
    }
    private fun invalid(key: String, value: String?) {
        val state = _state.value
        val drafts = if (value != null) state.invalid + (key to value) else state.invalid - key
        if (drafts == state.invalid) return
        _state.update { it.copy(invalid = drafts, results = if (value != null) emptyList() else it.results) }
        if (value != null) cancel()
        state.project?.let { save(it, drafts) }
    }
    fun edit(transform: (Project) -> Project) {
        val before = _state.value.project ?: return
        val next = transform(before)
        if (next == before) return
        cancel()
        val updated = next.copy(revision = before.revision + 1)
        fun ids(p: Project): Set<String> =
            p.groups.flatMap { g -> listOf(g.id) + g.parts.map { it.id } + g.stock.map { it.id } }.toSet()
        val removed = ids(before) - ids(updated)
        val removedKeys = removed.flatMap { prefix ->
            listOf("label", "kerf", "start", "end", "tail", "length", "quantity", "qty", "price").map {
                prefix +
                    it
            }
        }.toSet()
        _state.update { state ->
            state.copy(
                project = updated,
                results = emptyList(),
                message = null,
                invalid = state.invalid.filterKeys { it !in removedKeys }
            )
        }
        save(updated)
    }
    fun group(gid: String, f: (Group) -> Group) = edit { p ->
        p.copy(
            groups = p.groups.map {
                if (it.id ==
                    gid
                ) {
                    f(it)
                } else {
                    it
                }
            }
        )
    }
    fun objective(o: Objective) {
        if (_state.value.objective ==
            o
        ) {
            return
        }
        cancel()
        _state.update { it.copy(objective = o, results = emptyList()) }
    }
    fun calculate(): Boolean {
        val value = _state.value
        val p = value.project ?: return false
        val objective = value.objective
        if (value.invalid.isNotEmpty()) {
            messageResource(R.string.ui_correct_invalid)
            return false
        }
        InputValidator.error(p, Mode.AVAILABLE, objective)?.let {
            when (it) {
                "Add at least one part" -> messageResource(R.string.ui_no_parts)
                "Unknown purchase price" -> messageResource(R.string.ui_purchase_price_required)
                else -> message(it)
            }
            return false
        }
        cancel()
        _state.update { it.copy(running = true, results = emptyList(), message = null) }
        val ticket = epoch.ticket()
        calculation = viewModelScope.launch {
            try {
                val results = withContext(Dispatchers.Default) {
                    val job = currentCoroutineContext()[Job]!!
                    val opt = Solver.Options(cancelled = { !job.isActive })
                    buildList {
                        add(Solver.solve(p, Mode.AVAILABLE, objective, opt))
                        if (p.groups.any { g -> g.stock.any { it.origin == Origin.EXISTING } } &&
                            p.groups.any { g -> g.stock.any { it.origin == Origin.PURCHASE } }
                        ) {
                            add(Solver.solve(p, Mode.PURCHASE_ONLY, objective, opt))
                        }
                    }
                }
                if (epoch.current(
                        ticket
                    ) && _state.value.project?.id == p.id && _state.value.project?.revision == p.revision &&
                    _state.value.objective == objective &&
                    _state.value.invalid.isEmpty()
                ) {
                    _state.update { it.copy(running = false, results = results) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (epoch.current(ticket)) {
                    _state.update { it.copy(running = false, results = emptyList()) }
                    messageResource(R.string.ui_calculation_failed)
                }
            }
        }
        return true
    }
    fun cancel() {
        epoch.invalidate()
        calculation?.cancel()
        calculation = null
        _state.update { it.copy(running = false) }
    }
    fun restore(uri: Uri, onPreview: (Project) -> Unit) {
        cancel()
        val ticket = epoch.ticket()
        viewModelScope.launch {
            try {
                val p =
                    withContext(Dispatchers.IO) {
                        getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                            val data = input.readBounded(5 * 1024 * 1024)
                            ProjectJson.decode(data.strictUtf8(), true)
                        } ?: error("Could not read backup")
                    }
                if (epoch.current(ticket) && _state.value.project == null) onPreview(p)
            } catch (
                e: CancellationException
            ) {
                throw e
            } catch (e: Exception) {
                message(e.message ?: "Restore failed")
            }
        }
    }
    fun acceptRestore(p: Project) {
        cancel()
        _state.value = EditorState(project = p)
        save(p)
    }
    fun export(uri: Uri, kind: String, plan: Plan?, snapshot: Project?, letter: Boolean = false) {
        val current = _state.value
        if (!canExport(
                current.project,
                snapshot,
                current.invalid.isNotEmpty(),
                current.objective,
                current.results,
                kind,
                plan
            )
        ) {
            messageResource(R.string.ui_stale_request)
            return
        }
        val verifiedSnapshot = requireNotNull(snapshot)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    resolver.openOutputStream(uri, "wt")?.use { stream ->
                        when (kind) {
                            "backup" -> stream.write(ProjectJson.encode(verifiedSnapshot).toByteArray(Charsets.UTF_8))

                            "csv" -> stream.write(
                                Csv.plan(verifiedSnapshot, requireNotNull(plan)).toByteArray(Charsets.UTF_8)
                            )

                            "pdf" -> Reports.pdf(
                                getApplication<Application>(),
                                verifiedSnapshot,
                                requireNotNull(plan),
                                stream,
                                letter
                            )

                            else -> error("Unknown export")
                        }
                    } ?: error("Cannot open file")
                }
                messageResource(R.string.ui_file_saved)
            } catch (
                e: CancellationException
            ) {
                throw e
            } catch (e: Exception) {
                message(e.message ?: "Export failed")
            }
        }
    }
}

private val PageInset = 16.dp
private val CardInset = 16.dp
private val SectionGap = 12.dp
private val ActionGap = 8.dp

@Composable private fun Planner(vm: PlannerModel) {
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
                s.message?.let { message -> item { MessagePanel(message) { vm.message(null) } } }
                item {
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
                                    val w = size.width * fraction
                                    drawRect(
                                        if (index ==
                                            3
                                        ) {
                                            colors.tertiary
                                        } else {
                                            colors.primary
                                        },
                                        Offset(x, 0f),
                                        Size((w - gap).coerceAtLeast(0f), size.height)
                                    )
                                    x += w
                                }
                            }
                            Text(
                                stringResource(R.string.ui_home_explanation),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = {
                                vm.new(false)
                            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ui_new_project)) }
                        }
                    }
                }
                item {
                    ResponsiveActions(equalWidth = true) { actionModifier ->
                        OutlinedButton(onClick = {
                            vm.new(true)
                        }, modifier = actionModifier.testTag("home-sample")) {
                            Text(stringResource(R.string.ui_sample))
                        }
                        OutlinedButton(onClick = {
                            restorePicker.launch(arrayOf("application/json", "text/plain"))
                        }, modifier = actionModifier.testTag("home-restore")) {
                            Text(stringResource(R.string.ui_restore))
                        }
                    }
                }
                item {
                    OutlinedButton(onClick = {
                        showProfiles = true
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
                                    delete = row
                                }, modifier = actionModifier) { Text(stringResource(R.string.ui_delete)) }
                            }
                        }
                    }
                }
            }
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

@Composable private fun SectionHeading(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(CardInset), verticalArrangement = Arrangement.spacedBy(SectionGap)) {
            SectionHeading(title)
            content()
        }
    }
}

@Composable private fun MetricTile(value: String, label: String, accent: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (accent) colors.tertiaryContainer else colors.primaryContainer,
        contentColor = if (accent) colors.onTertiaryContainer else colors.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(Modifier.widthIn(min = 112.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable private fun MessagePanel(message: String, dismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = CardInset, vertical = ActionGap)) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("message-text").semantics { liveRegion = LiveRegionMode.Polite }
            )
            StartTextAction(stringResource(R.string.ui_dismiss), dismiss, Modifier.testTag("message-action"))
        }
    }
}

private enum class EditorSection(val title: Int) {
    SETUP(R.string.ui_setup),
    PARTS(R.string.ui_parts),
    STOCK(R.string.ui_stock),
    RESULTS(R.string.ui_results)
}

@Composable private fun ColumnScope.Editor(vm: PlannerModel, s: EditorState, p: Project) {
    var groupId by rememberSaveable { mutableStateOf(p.groups.first().id) }
    var section by rememberSaveable { mutableStateOf(EditorSection.SETUP) }
    var import by remember { mutableStateOf(false) }
    var saveProfile by remember { mutableStateOf(false) }
    var chooseProfile by remember { mutableStateOf(false) }
    var chooseNewGroupProfile by remember { mutableStateOf(false) }
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf(false) }
    val paperLetter by vm.letterPaper.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var letter by remember { mutableStateOf(paperLetter) }
    var exportPlan by remember { mutableStateOf<Plan?>(null) }
    var exportSnapshot by remember { mutableStateOf<Project?>(null) }
    val csv =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            uri?.let { vm.export(it, "csv", exportPlan, exportSnapshot) }
        }
    val pdf =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
            uri?.let { vm.export(it, "pdf", exportPlan, exportSnapshot, letter) }
        }
    val backup =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let { vm.export(it, "backup", null, exportSnapshot) }
        }
    val g = p.groups.firstOrNull { it.id == groupId } ?: p.groups.first()
    BackHandler { if (section.ordinal > 0) section = EditorSection.entries[section.ordinal - 1] else vm.close() }
    val newMaterial = stringResource(R.string.ui_new_material)
    val unitLabel = p.unit.label()
    val pieceCount = p.groups.sumOf { gg -> gg.parts.sumOf { it.quantity } }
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
                    ResponsiveActions { actionModifier ->
                        TextButton(onClick = {
                            vm.close()
                        }, modifier = actionModifier) { Text(stringResource(R.string.ui_projects)) }
                        TextButton(enabled = s.invalid.isEmpty(), onClick = {
                            exportSnapshot = p
                            backup.launch("cut-project.json")
                        }, modifier = actionModifier) { Text(stringResource(R.string.ui_project_backup)) }
                    }
                    Text(
                        p.name,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics {
                            heading()
                        }
                    )
                }
                if (section == EditorSection.SETUP) {
                    item("project-settings") {
                        SectionCard(stringResource(R.string.ui_project_settings)) {
                            Field(vm, "name", p.name, stringResource(R.string.ui_project_name), {
                                it.isNotBlank() &&
                                    it.codePointCount(0, it.length) <= 120
                            }) { v -> vm.edit { it.copy(name = v) } }
                        }
                    }
                }
                if (section == EditorSection.SETUP) {
                    item("measurement-settings") {
                        SectionCard(stringResource(R.string.ui_measurement_settings)) {
                            Text(
                                stringResource(R.string.ui_input_unit, p.unit.label()),
                                style = MaterialTheme.typography.titleSmall
                            )
                            FlowRow(
                                Modifier.selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ChoiceChip(selected = p.unit == UnitKind.MM, enabled = s.invalid.isEmpty(), onClick = {
                                    vm.edit { it.copy(unit = UnitKind.MM) }
                                }, label = { Text(stringResource(R.string.ui_mm)) })
                                ChoiceChip(
                                    selected = p.unit == UnitKind.INCH,
                                    enabled = s.invalid.isEmpty(),
                                    onClick = {
                                        vm.edit { it.copy(unit = UnitKind.INCH) }
                                    },
                                    label = { Text(stringResource(R.string.ui_inch)) }
                                )
                            }
                            if (p.groups.any { gg ->
                                    gg.stock.any {
                                        it.price != null ||
                                            s.invalid.containsKey(it.id + "price")
                                    }
                                }
                            ) {
                                Text(
                                    stringResource(R.string.ui_currency_locked, p.currency.orEmpty()),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Field(
                                    vm,
                                    "currency",
                                    p.currency ?: "",
                                    stringResource(
                                        R.string.ui_currency_code
                                    ),
                                    { v ->
                                        v.isEmpty() ||
                                            runCatching {
                                                java.util.Currency.getInstance(v).defaultFractionDigits >= 0
                                            }.getOrDefault(false)
                                    }
                                ) { v -> vm.edit { it.copy(currency = v.ifEmpty { null }) } }
                            }
                        }
                    }
                }
                if (section != EditorSection.RESULTS) {
                    item("material-picker") {
                        SectionCard(stringResource(R.string.ui_material_groups)) {
                            FlowRow(
                                Modifier.selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (material in p.groups) {
                                    ChoiceChip(selected = material.id == g.id, onClick = {
                                        groupId = material.id
                                    }, label = { Text(material.label) })
                                }
                            }
                            if (section == EditorSection.SETUP) {
                                ResponsiveActions { actionModifier ->
                                    TextButton(enabled = p.groups.size < 20, onClick = {
                                        val n = Group(id(), newMaterial, 0, 0, 0, 0, emptyList(), emptyList())
                                        vm.edit {
                                            it.copy(
                                                groups =
                                                    it.groups + n
                                            )
                                        }
                                        groupId = n.id
                                    }, modifier = actionModifier) { Text(stringResource(R.string.ui_add_group)) }
                                    TextButton(enabled = p.groups.size > 1, onClick = {
                                        vm.edit {
                                            it.copy(
                                                groups = it.groups.filterNot { gg ->
                                                    gg.id ==
                                                        g.id
                                                }
                                            )
                                        }
                                        groupId = p.groups.first { it.id != g.id }.id
                                    }, modifier = actionModifier) { Text(stringResource(R.string.ui_remove_group)) }
                                }
                                HorizontalDivider()
                                Text(
                                    stringResource(R.string.ui_saved_profiles),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.semantics {
                                        heading()
                                    }
                                )
                                if (profiles.isEmpty()) {
                                    Text(
                                        stringResource(R.string.ui_no_profiles),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                } else {
                                    Text(
                                        stringResource(R.string.ui_add_group_profile_hint),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    // Recent templates are directly accessible; all others remain in the chooser.
                                    for (profile in profiles.asReversed().take(2)) {
                                        OutlinedButton(
                                            enabled = p.groups.size < 20 && s.invalid.isEmpty(),
                                            onClick = {
                                                vm.addGroupFromProfile(profile)?.let { groupId = it }
                                            },
                                            modifier = Modifier.fillMaxWidth().testTag(
                                                "new-group-profile-" + profile.id
                                            )
                                        ) {
                                            Text(stringResource(R.string.ui_add_named_profile, profile.name))
                                        }
                                    }
                                    if (profiles.size >
                                        2
                                    ) {
                                        TextButton(
                                            enabled = p.groups.size < 20 && s.invalid.isEmpty(),
                                            onClick = {
                                                chooseNewGroupProfile =
                                                    true
                                            },
                                            modifier = Modifier.testTag("more-group-profiles")
                                        ) {
                                            Text(stringResource(R.string.ui_all_profiles))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (section == EditorSection.SETUP) {
                    item("group-settings-" + g.id) {
                        key(g.id, p.unit) {
                            SectionCard(stringResource(R.string.ui_cut_settings)) {
                                ResponsiveActions { actionModifier ->
                                    OutlinedButton(
                                        onClick = {
                                            chooseProfile = true
                                        },
                                        enabled = s.invalid.isEmpty(),
                                        modifier = actionModifier.testTag(
                                            "apply-profile"
                                        )
                                    ) {
                                        Text(stringResource(R.string.ui_apply_to_group))
                                    }
                                    TextButton(
                                        onClick = {
                                            saveProfile = true
                                        },
                                        enabled = s.invalid.isEmpty(),
                                        modifier = actionModifier.testTag(
                                            "save-profile"
                                        )
                                    ) {
                                        Text(stringResource(R.string.ui_save_profile))
                                    }
                                }
                                Field(vm, g.id + "label", g.label, stringResource(R.string.ui_group_name), {
                                    it.isNotBlank() &&
                                        it.codePointCount(0, it.length) <= 100
                                }) { v -> vm.group(g.id) { it.copy(label = v) } }
                                Dimension(
                                    vm,
                                    g.id + "kerf",
                                    g.kerf,
                                    p.unit,
                                    stringResource(R.string.ui_blade_kerf),
                                    true
                                ) { v ->
                                    vm.group(g.id) { it.copy(kerf = v) }
                                }
                                Dimension(
                                    vm,
                                    g.id + "start",
                                    g.startTrim,
                                    p.unit,
                                    stringResource(R.string.ui_start_trim),
                                    true
                                ) { v ->
                                    vm.group(g.id) { it.copy(startTrim = v) }
                                }
                                Dimension(
                                    vm,
                                    g.id + "end",
                                    g.endTrim,
                                    p.unit,
                                    stringResource(R.string.ui_end_trim),
                                    true
                                ) { v ->
                                    vm.group(g.id) { it.copy(endTrim = v) }
                                }
                                Dimension(
                                    vm,
                                    g.id + "tail",
                                    g.threshold,
                                    p.unit,
                                    stringResource(R.string.ui_reuse_threshold),
                                    true
                                ) { v ->
                                    vm.group(g.id) { it.copy(threshold = v) }
                                }
                                Text(
                                    stringResource(R.string.ui_each_piece_reserves_one_kerf_trims_include_their_b),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                if (section == EditorSection.PARTS) {
                    item("parts-header") {
                        SectionHeading(
                            stringResource(R.string.ui_parts),
                            pluralStringResource(
                                R.plurals.ui_count_pieces,
                                g.parts.sumOf {
                                    it.quantity
                                },
                                g.parts.sumOf { it.quantity }
                            )
                        )
                        if (g.parts.isEmpty()) {
                            Text(
                                stringResource(R.string.ui_no_parts),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    item("part-actions-" + g.id) {
                        FlowRow {
                            TextButton(
                                enabled = p.groups.sumOf { gg ->
                                    gg.parts.sumOf { it.quantity }
                                } < 500,
                                onClick = {
                                    vm.group(g.id) {
                                        it.copy(
                                            parts =
                                                it.parts + PartRow(id(), "", 1000 * MM, 1)
                                        )
                                    }
                                }
                            ) { Text(stringResource(R.string.ui_add_part)) }
                            TextButton(onClick = { import = true }) { Text(stringResource(R.string.ui_csv_paste)) }
                        }
                    }
                    itemsIndexed(g.parts, key = { _, r -> "part-" + r.id }) { index, r ->
                        key(g.id, p.unit) {
                            OutlinedCard(
                                Modifier.fillMaxWidth(),
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                )
                            ) {
                                Column(
                                    Modifier.padding(CardInset),
                                    verticalArrangement = Arrangement.spacedBy(ActionGap)
                                ) {
                                    Text(
                                        stringResource(R.string.ui_part_row, index + 1),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Field(vm, r.id + "label", r.label, stringResource(R.string.ui_part_label), {
                                        it.codePointCount(0, it.length) <=
                                            100
                                    }) { v ->
                                        vm.group(g.id) { gg ->
                                            gg.copy(
                                                parts = gg.parts.map {
                                                    if (it.id ==
                                                        r.id
                                                    ) {
                                                        it.copy(label = v)
                                                    } else {
                                                        it
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    Dimension(
                                        vm,
                                        r.id + "length",
                                        r.length,
                                        p.unit,
                                        stringResource(R.string.ui_finished_length),
                                        false
                                    ) { v ->
                                        vm.group(g.id) { gg ->
                                            gg.copy(
                                                parts = gg.parts.map {
                                                    if (it.id ==
                                                        r.id
                                                    ) {
                                                        it.copy(length = v)
                                                    } else {
                                                        it
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    Field(
                                        vm,
                                        r.id + "quantity",
                                        r.quantity.toString(),
                                        stringResource(
                                            R.string.ui_quantity
                                        ),
                                        {
                                            (
                                                it.toIntOrNull()?.let { n ->
                                                    n in
                                                        1..500 &&
                                                        p.groups.sumOf { gg ->
                                                            gg.parts.sumOf { it.quantity }
                                                        } - r.quantity +
                                                        n <=
                                                        500
                                                } ==
                                                    true
                                                )
                                        }
                                    ) { v ->
                                        vm.group(g.id) { gg ->
                                            gg.copy(
                                                parts = gg.parts.map {
                                                    if (it.id ==
                                                        r.id
                                                    ) {
                                                        it.copy(quantity = v.toInt())
                                                    } else {
                                                        it
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    FlowRow {
                                        TextButton(enabled = index > 0, onClick = {
                                            vm.group(g.id) { gg ->
                                                gg.copy(
                                                    parts = gg.parts.toMutableList().apply {
                                                        add(index - 1, removeAt(index))
                                                    }
                                                )
                                            }
                                        }) { Text(stringResource(R.string.ui_move_up)) }
                                        TextButton(enabled = index < g.parts.lastIndex, onClick = {
                                            vm.group(g.id) { gg ->
                                                gg.copy(
                                                    parts = gg.parts.toMutableList().apply {
                                                        add(index + 1, removeAt(index))
                                                    }
                                                )
                                            }
                                        }) { Text(stringResource(R.string.ui_move_down)) }
                                    }
                                    FlowRow {
                                        TextButton(
                                            enabled = p.groups.sumOf { gg ->
                                                gg.parts.sumOf { it.quantity }
                                            } + r.quantity <= 500,
                                            onClick = {
                                                vm.group(g.id) {
                                                    it.copy(
                                                        parts =
                                                            it.parts + r.copy(id = id())
                                                    )
                                                }
                                            }
                                        ) { Text(stringResource(R.string.ui_duplicate)) }
                                        TextButton(onClick = {
                                            vm.group(g.id) {
                                                it.copy(parts = it.parts.filterNot { rr -> rr.id == r.id })
                                            }
                                        }) { Text(stringResource(R.string.ui_remove)) }
                                    }
                                }
                            }
                        }
                    }
                }
                if (section == EditorSection.STOCK) {
                    item("stock-header") {
                        SectionHeading(stringResource(R.string.ui_stock), stringResource(R.string.ui_stock_subtitle))
                        if (g.stock.isEmpty()) {
                            Text(
                                stringResource(R.string.ui_no_stock),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    item("stock-actions-" + g.id) {
                        FlowRow {
                            TextButton(enabled = p.groups.sumOf { it.stock.size } < 200, onClick = {
                                vm.group(g.id) {
                                    it.copy(
                                        stock =
                                            it.stock + StockRow(id(), "", 6000 * MM, Origin.EXISTING, 1)
                                    )
                                }
                            }) { Text(stringResource(R.string.ui_add_existing)) }
                            TextButton(enabled = p.groups.sumOf { it.stock.size } < 200, onClick = {
                                vm.group(g.id) {
                                    it.copy(
                                        stock =
                                            it.stock + StockRow(id(), "", 6000 * MM, Origin.PURCHASE, null)
                                    )
                                }
                            }) { Text(stringResource(R.string.ui_add_purchase)) }
                        }
                    }
                    items(g.stock, key = { r -> "stock-" + r.id }) { r ->
                        key(g.id, p.unit) {
                            OutlinedCard(
                                Modifier.fillMaxWidth(),
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                )
                            ) {
                                Column(
                                    Modifier.padding(CardInset),
                                    verticalArrangement = Arrangement.spacedBy(ActionGap)
                                ) {
                                    Text(
                                        "${Reports.stockReference(
                                            p.groups.indexOfFirst {
                                                it.id == g.id
                                            },
                                            g,
                                            r
                                        )} ${r.origin.label()}"
                                    )
                                    Field(vm, r.id + "label", r.label, stringResource(R.string.ui_stock_label), {
                                        it.codePointCount(0, it.length) <=
                                            100
                                    }) { v ->
                                        vm.group(g.id) { gg ->
                                            gg.copy(
                                                stock = gg.stock.map {
                                                    if (it.id ==
                                                        r.id
                                                    ) {
                                                        it.copy(label = v)
                                                    } else {
                                                        it
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    Dimension(
                                        vm,
                                        r.id + "length",
                                        r.length,
                                        p.unit,
                                        stringResource(R.string.ui_stock_length),
                                        false
                                    ) { v ->
                                        vm.group(g.id) { gg ->
                                            gg.copy(
                                                stock = gg.stock.map {
                                                    if (it.id ==
                                                        r.id
                                                    ) {
                                                        it.copy(length = v)
                                                    } else {
                                                        it
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    Field(
                                        vm,
                                        r.id + "qty",
                                        r.quantity?.toString() ?: "",
                                        if (r.origin ==
                                            Origin.PURCHASE
                                        ) {
                                            stringResource(R.string.ui_stock_maximum)
                                        } else {
                                            stringResource(R.string.ui_available_count)
                                        },
                                        {
                                            (
                                                r.origin ==
                                                    Origin.PURCHASE &&
                                                    it.isEmpty()
                                                ) ||
                                                (it.toIntOrNull()?.let { n -> n in 1..500 } == true)
                                        }
                                    ) { v ->
                                        vm.group(g.id) { gg ->
                                            gg.copy(
                                                stock = gg.stock.map {
                                                    if (it.id ==
                                                        r.id
                                                    ) {
                                                        it.copy(quantity = v.toIntOrNull())
                                                    } else {
                                                        it
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    if (r.origin == Origin.PURCHASE && p.currency != null &&
                                        !s.invalid.containsKey("currency")
                                    ) {
                                        val currency = requireNotNull(p.currency)
                                        val sep = DecimalFormatSymbols.getInstance().decimalSeparator
                                        Field(
                                            vm,
                                            r.id + "price",
                                            r.price?.let {
                                                Money.display(it, currency).replace('.', sep)
                                            } ?: "",
                                            stringResource(R.string.ui_bar_price, currency),
                                            { it.isEmpty() || runCatching { Money.parse(it, currency, sep) }.isSuccess }
                                        ) { v ->
                                            vm.group(g.id) { gg ->
                                                gg.copy(
                                                    stock = gg.stock.map {
                                                        if (it.id ==
                                                            r.id
                                                        ) {
                                                            it.copy(
                                                                price = v.takeIf(String::isNotEmpty)?.let {
                                                                    Money.parse(it, currency, sep)
                                                                }
                                                            )
                                                        } else {
                                                            it
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    TextButton(onClick = {
                                        vm.group(g.id) { it.copy(stock = it.stock.filterNot { ss -> ss.id == r.id }) }
                                    }) { Text(stringResource(R.string.ui_remove_stock)) }
                                }
                            }
                        }
                    }
                }
                if (section == EditorSection.SETUP) {
                    item("optimization") {
                        SectionCard(stringResource(R.string.ui_optimization)) {
                            Text(stringResource(R.string.ui_current_objective, s.objective.label()))
                            FlowRow(
                                Modifier.selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ChoiceChip(selected = s.objective == Objective.PURCHASE_LENGTH, onClick = {
                                    vm.objective(Objective.PURCHASE_LENGTH)
                                }, label = { Text(stringResource(R.string.ui_purchase_length)) })
                                ChoiceChip(
                                    selected = s.objective == Objective.PURCHASE_COST,
                                    enabled = p.groups.none { gg ->
                                        gg.stock.any {
                                            it.origin ==
                                                Origin.PURCHASE &&
                                                it.price == null
                                        }
                                    },
                                    onClick = {
                                        vm.objective(Objective.PURCHASE_COST)
                                    },
                                    label = { Text(stringResource(R.string.ui_purchase_cost)) }
                                )
                            }
                        }
                    }
                }
                if (section == EditorSection.RESULTS) {
                    if (s.results.isEmpty()) {
                        item("empty-results") {
                            SectionHeading(
                                stringResource(R.string.ui_results),
                                stringResource(if (s.running) R.string.ui_calculating else R.string.ui_no_results)
                            )
                            if (s.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
                        }
                    }
                    if (s.results.isNotEmpty()) {
                        item("result-selector") {
                            SectionHeading(stringResource(R.string.ui_results))
                            if (s.results.size >
                                1
                            ) {
                                FlowRow(
                                    Modifier.selectableGroup(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for ((i, result) in s.results.withIndex()) {
                                        ChoiceChip(selected = selected == i, onClick = { selected = i }, label = {
                                            Text(
                                                stringResource(
                                                    R.string.ui_mode_status,
                                                    (
                                                        result.plan?.mode
                                                            ?: if (i == 0) Mode.AVAILABLE else Mode.PURCHASE_ONLY
                                                        ).label(),
                                                    result.outcome.label()
                                                )
                                            )
                                        })
                                    }
                                }
                            }
                        }
                        val result = s.results[selected.coerceIn(0, s.results.lastIndex)]
                        val plan = result.plan
                        if (plan != null) {
                            val complete = plan.outcome in listOf(Outcome.OPTIMAL, Outcome.COMPLETE_BEST_FOUND)
                            val decimal = DecimalFormatSymbols.getInstance().decimalSeparator
                            fun dim(value: Long): String {
                                val shown = Lengths.display(value, p.unit).replace('.', decimal)
                                return shown + " " + unitLabel + (
                                    if (shown.startsWith(
                                            "≈"
                                        )
                                    ) {
                                        " (${Lengths.exactMm(value)} mm)"
                                    } else {
                                        ""
                                    }
                                    )
                            }
                            item("result-summary") {
                                SectionCard(plan.outcome.label()) {
                                    val total = plan.totals
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        MetricTile(total.count.toString(), stringResource(R.string.ui_bars_used))
                                        MetricTile(dim(total.scrap), stringResource(R.string.ui_scrap), accent = true)
                                    }
                                    val price =
                                        total.cost?.let { cost ->
                                            p.currency?.let { currency ->
                                                Money.display(cost, currency) + " " + currency
                                            }
                                                ?: "$cost minor units"
                                        }
                                            ?: stringResource(R.string.ui_unknown)
                                    Text(stringResource(R.string.ui_purchase_summary, dim(total.purchased), price))
                                    if (s.results.size == 2 &&
                                        s.results.all {
                                            it.outcome in
                                                setOf(Outcome.OPTIMAL, Outcome.COMPLETE_BEST_FOUND)
                                        }
                                    ) {
                                        val a = s.results[0].plan!!.totals
                                        val b = s.results[1].plan!!.totals
                                        Text(
                                            stringResource(
                                                R.string.ui_purchase_compare,
                                                dim(a.purchased),
                                                dim(b.purchased)
                                            )
                                        )
                                        if (a.cost != null && b.cost != null &&
                                            p.currency != null
                                        ) {
                                            Text(
                                                stringResource(
                                                    R.string.ui_cost_compare,
                                                    Money.display(a.cost!!, p.currency!!),
                                                    Money.display(b.cost!!, p.currency!!),
                                                    p.currency!!
                                                )
                                            )
                                        }
                                    }
                                    Text(
                                        stringResource(
                                            R.string.ui_finished_summary,
                                            dim(total.finished),
                                            pluralStringResource(R.plurals.ui_count_bars, total.count, total.count)
                                        )
                                    )
                                    Text(stringResource(R.string.ui_gross_stock, dim(total.gross)))
                                    if (total.gross >
                                        0
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.ui_yield,
                                                total.finished.toBigDecimal().multiply(
                                                    100.toBigDecimal()
                                                ).divide(
                                                    total.gross.toBigDecimal(),
                                                    2,
                                                    java.math.RoundingMode.HALF_UP
                                                ).toPlainString()
                                            )
                                        )
                                    }
                                    Text(
                                        stringResource(
                                            R.string.ui_loss_summary,
                                            dim(total.kerf),
                                            dim(total.trim),
                                            dim(total.reusable),
                                            dim(total.scrap)
                                        )
                                    )
                                    ResponsiveActions { actionModifier ->
                                        Button(enabled = complete, onClick = {
                                            exportSnapshot = p
                                            exportPlan = plan
                                            letter = paperLetter
                                            preview = true
                                        }, modifier = actionModifier) { Text(stringResource(R.string.ui_pdf_preview)) }
                                        OutlinedButton(enabled = complete, onClick = {
                                            exportSnapshot = p
                                            exportPlan = plan
                                            csv.launch("cut-plan.csv")
                                        }, modifier = actionModifier) { Text(stringResource(R.string.ui_csv_export)) }
                                    }
                                }
                            }
                            for ((groupIndex, pair) in p.groups.zip(plan.groups).withIndex()) {
                                val (mg, gp) = pair
                                item("result-group-" + mg.id) {
                                    Text(mg.label, style = MaterialTheme.typography.titleMedium)
                                    Text(stringResource(R.string.ui_unassigned_count, gp.unassigned.size))
                                    for ((stockId, bars) in gp.bars.groupBy { it.stockId }) {
                                        val stock = mg.stock.first { it.id == stockId }
                                        Text(
                                            Reports.stockSummary(
                                                context,
                                                groupIndex,
                                                mg,
                                                stock,
                                                bars.size,
                                                dim(stock.length)
                                            )
                                        )
                                    }
                                    if (gp.unassigned.isNotEmpty()) {
                                        Text(
                                            gp.unassigned.joinToString(" · ") { pc ->
                                                val row = mg.parts.first {
                                                    it.id ==
                                                        pc.rowId
                                                }
                                                "${row.label} #${pc.ordinal}: ${dim(row.length)}"
                                            }
                                        )
                                    }
                                }
                                items(gp.bars, key = { b ->
                                    "bar-" + mg.id.length + ":" + mg.id + b.stockId.length + ":" + b.stockId + ":" +
                                        b.ordinal
                                }) { b ->
                                    val stock = mg.stock.first { it.id == b.stockId }
                                    SectionCard(
                                        Reports.barSummary(context, groupIndex, mg, stock, b.ordinal, dim(stock.length))
                                    ) {
                                        CutDiagram(mg, b, stock)
                                        Text(
                                            b.pieces.joinToString(" · ") { pc ->
                                                val r = mg.parts.first { it.id == pc.rowId }
                                                "${r.label} #${pc.ordinal}: ${dim(r.length)}"
                                            }
                                        )
                                        Text(
                                            stringResource(
                                                R.string.ui_bar_loss,
                                                Lengths.exactMm(b.kerf),
                                                Lengths.exactMm(b.trim),
                                                Lengths.exactMm(b.remainder),
                                                b.tail.label()
                                            ),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        } else {
                            item("result-error") { Text(result.error ?: result.outcome.label()) }
                        }
                    }
                }
            }
        }
    }
    if (!keyboardVisible) {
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
                Button(onClick = { section = destination }, modifier = Modifier.fillMaxWidth().testTag("next")) {
                    Text(stringResource(R.string.ui_next_section, stringResource(destination.title)))
                }
            } else {
                Button(
                    enabled = s.invalid.isEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag(
                        "calculate"
                    ),
                    onClick = {
                        if (vm.calculate()) {
                            selected = 0
                            section = EditorSection.RESULTS
                        }
                    }
                ) {
                    Text(stringResource(if (s.results.isNotEmpty()) R.string.ui_recalculate else R.string.ui_calculate))
                }
            }
        }
    }
    if (saveProfile) {
        SaveProfileDialog(
            g,
            profiles,
            p.unit,
            onDismiss = { saveProfile = false },
            onSave = { name -> vm.saveProfile(g.id, name) { saveProfile = false } }
        )
    }
    if (chooseProfile) {
        ProfileChooserDialog(
            profiles,
            g,
            p.unit,
            onDismiss = { chooseProfile = false },
            onApply = { profile ->
                vm.applyProfile(g.id, profile)
                chooseProfile = false
            },
            onDelete = { profile -> vm.deleteProfile(profile.id) { chooseProfile = false } }
        )
    }
    if (chooseNewGroupProfile) {
        ProfileChooserDialog(
            profiles,
            null,
            p.unit,
            onDismiss = { chooseNewGroupProfile = false },
            onApply = { profile ->
                vm.addGroupFromProfile(profile)?.let { groupId = it }
                chooseNewGroupProfile = false
            },
            onDelete = null
        )
    }
    if (import) {
        ImportDialog(
            p.unit,
            500 - p.groups.sumOf { gg ->
                gg.parts.sumOf { it.quantity }
            },
            onDismiss = { import = false },
            onCommit = { rows ->
                if (p.groups.sumOf { gg -> gg.parts.sumOf { it.quantity } } +
                    rows.sumOf { it.quantity } <=
                    500
                ) {
                    vm.group(g.id) { it.copy(parts = it.parts + rows) }
                    import = false
                } else {
                    vm.messageResource(R.string.ui_max_pieces)
                }
            }
        )
    }
    if (preview) {
        val snapshot = exportSnapshot
        val plan = exportPlan
        if (snapshot != null &&
            plan != null
        ) {
            AlertDialog(onDismissRequest = {
                preview = false
            }, title = { Text(stringResource(R.string.ui_workshop_report_preview)) }, text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    PdfPreview(snapshot, plan, letter)
                    Text(Reports.summary(context, snapshot, plan).joinToString("\n"))
                    LabeledCheckbox(letter, {
                        letter = it
                        vm.setLetterPaper(it)
                    }, stringResource(R.string.ui_letter_paper_unchecked_a4))
                }
            }, confirmButton = {
                TextButton(onClick = {
                    preview = false
                    pdf.launch("cut-plan.pdf")
                }) { Text(stringResource(R.string.ui_save_pdf)) }
            }, dismissButton = {
                TextButton(onClick = {
                    preview =
                        false
                }) { Text(stringResource(R.string.ui_cancel)) }
            })
        }
    }
}

/** Large text actions use the full available width instead of competing for a row. */
@Composable private fun ResponsiveActions(equalWidth: Boolean = false, content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (LocalDensity.current.fontScale >= 1.3f || maxWidth < 260.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(ActionGap)) { content(Modifier.fillMaxWidth()) }
        } else if (equalWidth) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ActionGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                content(Modifier.weight(1f))
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ActionGap),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                content(Modifier)
            }
        }
    }
}

/** Keep the visible label aligned with adjacent text, without reducing its tap target. */
@Composable private fun StartTextAction(label: String, onClick: () -> Unit, labelModifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)
    ) {
        Text(label, modifier = Modifier.fillMaxWidth().then(labelModifier))
    }
}

/**
 * A choice control with a minimum 48dp actual semantic/clickable surface.
 * Material FilterChip's compact inner bounds can expose a shorter touch
 * target to accessibility even when its outer layout modifier is taller.
 */
@Composable private fun ChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.RadioButton
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (!enabled) {
        colors.onSurface.copy(alpha = .38f)
    } else if (selected) {
        colors.onSecondaryContainer
    } else {
        colors.onSurfaceVariant
    }
    Surface(
        modifier = modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, enabled = enabled, role = role),
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.secondaryContainer else colors.surface,
        contentColor = foreground,
        border = BorderStroke(1.dp, if (enabled) colors.outline else colors.outline.copy(alpha = .38f))
    ) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge, content = label)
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

@Composable private fun ColumnScope.ProfileLibrary(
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
    val validLengths = purchaseLengths != null && purchaseLengths.size <= 200 && purchaseLengths.all { it > 0L } &&
        purchaseLengths.distinct() == purchaseLengths
    val duplicate = profiles.any { it.id != existing?.id && it.name.equals(name.trim(), ignoreCase = true) }
    val valid = MaterialProfile.validName(name.trim()) && MaterialProfile.validName(material.trim()) &&
        !duplicate && values.all { it != null } && validLengths
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(if (existing == null) R.string.ui_new_profile else R.string.ui_edit_profile)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.ui_profile_edit_info))
                OutlinedTextField(
                    name,
                    {
                        if (it.length <=
                            400
                        ) {
                            name = it
                        }
                    },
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
                    {
                        if (it.length <=
                            400
                        ) {
                            material = it
                        }
                    },
                    label = { Text(stringResource(R.string.ui_material_name)) },
                    modifier = Modifier.fillMaxWidth().testTag("library-profile-material"),
                    singleLine = true
                )
                ProfileMmField(kerf, { kerf = it }, R.string.ui_blade_kerf, values[0] == null)
                ProfileMmField(start, { start = it }, R.string.ui_start_trim, values[1] == null)
                ProfileMmField(end, { end = it }, R.string.ui_end_trim, values[2] == null)
                ProfileMmField(tail, { tail = it }, R.string.ui_reuse_threshold, values[3] == null)
                OutlinedTextField(
                    lengths,
                    { if (it.length <= 6000) lengths = it },
                    label = {
                        Text(stringResource(R.string.ui_profile_purchase_mm))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("library-profile-lengths"),
                    minLines = 2,
                    maxLines = 4,
                    isError = !validLengths,
                    supportingText = {
                        Text(
                            stringResource(
                                if (validLengths) {
                                    R.string.ui_profile_purchase_hint
                                } else {
                                    R.string.ui_profile_purchase_invalid
                                }
                            )
                        )
                    }
                )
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

@Composable private fun SaveProfileDialog(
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

@Composable private fun ProfileChooserDialog(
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

@Composable private fun UnitKind.label() = stringResource(if (this == UnitKind.MM) R.string.ui_mm else R.string.ui_inch)

@Composable private fun Origin.label() = stringResource(
    if (this ==
        Origin.EXISTING
    ) {
        R.string.ui_origin_existing
    } else {
        R.string.ui_origin_purchase
    }
)

@Composable private fun Mode.label() = stringResource(
    if (this ==
        Mode.AVAILABLE
    ) {
        R.string.ui_mode_available
    } else {
        R.string.ui_mode_purchase
    }
)

@Composable private fun Objective.label() = stringResource(
    if (this ==
        Objective.PURCHASE_LENGTH
    ) {
        R.string.ui_purchase_length
    } else {
        R.string.ui_purchase_cost
    }
)

@Composable private fun Tail.label() = stringResource(
    when (this) {
        Tail.NONE -> R.string.ui_tail_none
        Tail.REUSABLE -> R.string.ui_tail_reusable
        Tail.SCRAP -> R.string.ui_tail_scrap
    }
)

@Composable private fun Outcome.label() = stringResource(
    when (this) {
        Outcome.OPTIMAL -> R.string.ui_proven_optimal
        Outcome.COMPLETE_BEST_FOUND -> R.string.ui_best_plan_found
        Outcome.INFEASIBLE_PROVEN -> R.string.ui_infeasible
        Outcome.SEARCH_INCOMPLETE -> R.string.ui_search_incomplete
        Outcome.CANCELLED -> R.string.ui_status_cancelled
        Outcome.INVALID_INPUT -> R.string.ui_status_invalid_input
        Outcome.INTERNAL_ERROR -> R.string.ui_status_internal_error
    }
)

@Composable private fun Field(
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

@Composable private fun Dimension(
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

@Composable private fun CutDiagram(g: Group, b: Bar, s: StockRow) {
    val part = MaterialTheme.colorScheme.primary
    val tail = MaterialTheme.colorScheme.tertiary
    val description = stringResource(R.string.ui_cut_diagram_description)
    Canvas(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = description }) {
        var x = 0f
        fun draw(l: Long, c: Color) {
            val w = (l.toDouble() / s.length * size.width).toFloat()
            drawRect(c, Offset(x, 0f), Size(w, size.height))
            x +=
                w
        }
        draw(g.startTrim, Color.Gray)
        for (pc in b.pieces) {
            draw(g.parts.first { it.id == pc.rowId }.length, part)
            draw(
                if (b.kerf ==
                    0L
                ) {
                    0
                } else {
                    g.kerf
                },
                Color.Black
            )
        }
        draw(g.endTrim, Color.Gray)
        draw(b.remainder, tail)
    }
}

@Composable private fun LabeledCheckbox(checked: Boolean, changed: (Boolean) -> Unit, label: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 48.dp
        ).toggleable(checked, role = Role.Checkbox, onValueChange = changed),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}

private data class ImportRequest(
    val text: String,
    val delimiter: Char,
    val header: Boolean,
    val label: String,
    val length: String,
    val quantity: String,
    val decimalSeparator: Char
)

@Composable private fun ImportDialog(
    unit: UnitKind,
    remainingPieces: Int,
    onDismiss: () -> Unit,
    onCommit: (List<PartRow>) -> Unit
) {
    var text by remember { mutableStateOf("label,length,quantity\n") }
    var parsed by remember { mutableStateOf<PartImport.Preview?>(null) }
    var delimiter by remember { mutableStateOf(',') }
    var decimalSeparator by remember { mutableStateOf('.') }
    var header by remember { mutableStateOf(true) }
    var labelColumn by remember { mutableStateOf("1") }
    var lengthColumn by remember { mutableStateOf("2") }
    var quantityColumn by remember { mutableStateOf("3") }
    var request by remember { mutableStateOf<ImportRequest?>(null) }
    var parsing by remember { mutableStateOf(false) }
    var editEpoch by remember { mutableIntStateOf(0) }
    fun reset() {
        editEpoch++
        request = null
        parsed = null
        parsing = false
    }
    LaunchedEffect(request) {
        val input = request ?: return@LaunchedEffect
        val result = withContext(Dispatchers.Default) {
            runCatching {
                Csv.parts(
                    input.text,
                    unit,
                    input.delimiter,
                    PartImport.Mapping(
                        input.label.takeIf {
                            it.isNotBlank()
                        }?.toInt()?.minus(1),
                        input.length.toInt() - 1,
                        input.quantity.toInt() - 1
                    ),
                    input.header,
                    input.decimalSeparator
                )
            }.getOrElse { PartImport.Preview(emptyList(), listOf(it.message ?: "Malformed CSV")) }
        }
        if (request == input) {
            parsed = result
            parsing = false
            request = null
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            reset()
            val readEpoch = editEpoch
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val bytes = input.readBounded(1024 * 1024)
                            require(bytes.size <= 1024 * 1024)
                            bytes.strictUtf8()
                        }
                            ?: error("Cannot open file")
                    }
                }
                    .onSuccess { v ->
                        if (editEpoch ==
                            readEpoch
                        ) {
                            reset()
                            text = v
                        }
                    }.onFailure { e ->
                        if (editEpoch ==
                            readEpoch
                        ) {
                            parsed = PartImport.Preview(emptyList(), listOf(e.message ?: "Read failed"))
                        }
                    }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.ui_import_parts, unit.label()))
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    TextButton(onClick = {
                        picker.launch(arrayOf("text/*", "application/octet-stream"))
                    }) { Text(stringResource(R.string.ui_choose_a_file)) }
                    Text(stringResource(R.string.ui_delimiter), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((value, label) in listOf(
                            ',' to R.string.ui_delimiter_comma,
                            ';' to R.string.ui_delimiter_semicolon,
                            '\t' to R.string.ui_delimiter_tab
                        )) {
                            ChoiceChip(selected = delimiter == value, onClick = {
                                delimiter = value
                                reset()
                            }, label = { Text(stringResource(label)) })
                        }
                    }
                    Text(stringResource(R.string.ui_decimal_separator), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((value, label) in listOf(
                            '.' to R.string.ui_decimal_dot,
                            ',' to R.string.ui_decimal_comma
                        )) {
                            ChoiceChip(selected = decimalSeparator == value, onClick = {
                                decimalSeparator = value
                                reset()
                            }, label = { Text(stringResource(label)) })
                        }
                    }
                    OutlinedTextField(value = text, onValueChange = {
                        if (it.length <=
                            1024 * 1024
                        ) {
                            text = it
                            reset()
                        }
                    }, label = { Text(stringResource(R.string.ui_paste_label_length_quantity)) }, maxLines = 6)
                    LabeledCheckbox(header, {
                        header = it
                        reset()
                    }, stringResource(R.string.ui_first_row_header))
                    Text(stringResource(R.string.ui_mapping_help))
                    OutlinedTextField(value = labelColumn, onValueChange = {
                        labelColumn = it.take(3)
                        reset()
                    }, label = {
                        Text(stringResource(R.string.ui_label_column))
                    }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = lengthColumn, onValueChange = {
                        lengthColumn = it.take(3)
                        reset()
                    }, label = {
                        Text(stringResource(R.string.ui_length_column))
                    }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(value = quantityColumn, onValueChange = {
                        quantityColumn = it.take(3)
                        reset()
                    }, label = {
                        Text(stringResource(R.string.ui_quantity_column))
                    }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Button(enabled = !parsing, onClick = {
                        editEpoch++
                        parsed = null
                        parsing = true
                        request =
                            ImportRequest(
                                text,
                                delimiter,
                                header,
                                labelColumn,
                                lengthColumn,
                                quantityColumn,
                                decimalSeparator
                            )
                    }) { Text(stringResource(R.string.ui_preview)) }
                    if (parsing) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                parsed?.let { result ->
                    item {
                        Text(
                            stringResource(
                                R.string.ui_import_count,
                                pluralStringResource(R.plurals.ui_count_rows, result.rows.size, result.rows.size),
                                pluralStringResource(
                                    R.plurals.ui_count_pieces,
                                    result.rows.sumOf {
                                        it.quantity
                                    },
                                    result.rows.sumOf { it.quantity }
                                )
                            )
                        )
                        if (result.rows.sumOf { it.quantity } > remainingPieces) {
                            Text(
                                pluralStringResource(R.plurals.ui_import_remaining, remainingPieces, remainingPieces),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    items(result.errors) { Text(it, color = MaterialTheme.colorScheme.error) }
                    items(result.rows, key = {
                        it.id
                    }) { Text("${it.label}: ${Lengths.display(it.length,unit)} × ${it.quantity}") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled =
                    parsed?.let {
                        it.errors.isEmpty() && it.rows.isNotEmpty() &&
                            it.rows.sumOf { r -> r.quantity } <= remainingPieces
                    } == true,
                onClick = { onCommit(parsed!!.rows) }
            ) { Text(stringResource(R.string.ui_import)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) } }
    )
}

private data class RenderedPage(val bitmap: android.graphics.Bitmap, val page: Int, val pages: Int)

@Composable private fun PdfPreview(p: Project, plan: Plan, letter: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var index by remember(letter) { mutableIntStateOf(0) }
    val result by produceState<kotlin.Result<RenderedPage>?>(
        null,
        p.id,
        p.revision,
        plan.mode,
        plan.objective,
        letter,
        index
    ) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = java.io.File.createTempFile("cut-preview-", ".pdf", context.cacheDir)
                try {
                    file.outputStream().use { Reports.pdf(context, p, plan, it, letter) }
                    val descriptor = android.os.ParcelFileDescriptor.open(
                        file,
                        android.os.ParcelFileDescriptor.MODE_READ_ONLY
                    )
                    val renderer = try {
                        android.graphics.pdf.PdfRenderer(descriptor)
                    } catch (
                        e: Exception
                    ) {
                        descriptor.close()
                        throw e
                    }
                    renderer.use { r ->
                        val pageIndex = index.coerceIn(0, r.pageCount - 1)
                        r.openPage(pageIndex).use { page ->
                            val bitmap = android.graphics.Bitmap.createBitmap(
                                page.width,
                                page.height,
                                android.graphics.Bitmap.Config.ARGB_8888
                            )
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(
                                bitmap,
                                null,
                                null,
                                android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )
                            RenderedPage(bitmap, pageIndex, r.pageCount)
                        }
                    }
                } finally {
                    file.delete()
                }
            }
        }
    }
    val page = result?.getOrNull()
    when {
        page != null -> {
            Image(
                page.bitmap.asImageBitmap(),
                contentDescription = stringResource(
                    R.string.ui_pdf_page_description,
                    page.page + 1,
                    page.pages
                ),
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)
            )
            FlowRow {
                TextButton(enabled = page.page > 0, onClick = {
                    index = page.page - 1
                }) { Text(stringResource(R.string.ui_previous_page)) }
                Text("${page.page + 1}/${page.pages}")
                TextButton(enabled = page.page + 1 < page.pages, onClick = {
                    index = page.page + 1
                }) { Text(stringResource(R.string.ui_next_page)) }
            }
        }

        result == null -> LinearProgressIndicator(Modifier.fillMaxWidth())

        else -> Text(
            stringResource(R.string.ui_preview_unavailable, result?.exceptionOrNull()?.message.orEmpty()),
            color = MaterialTheme.colorScheme.error
        )
    }
}
