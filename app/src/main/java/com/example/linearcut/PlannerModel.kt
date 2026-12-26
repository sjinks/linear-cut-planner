package com.example.linearcut

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.InputValidator
import com.example.linearcut.solver.Mode
import com.example.linearcut.solver.Objective
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.Result
import com.example.linearcut.solver.Solver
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
