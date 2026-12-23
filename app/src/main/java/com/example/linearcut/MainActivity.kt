@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.linearcut

import android.app.Application
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.Alignment
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.AndroidViewModel
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import android.content.Context
import org.json.JSONObject
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.linearcut.solver.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.text.DecimalFormatSymbols

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme=if(isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(modifier=Modifier.fillMaxSize()) { Planner(viewModel()) }
            }
        }
    }
}

data class EditorState(val project: Project?=null, val running: Boolean=false, val results: List<Result> = emptyList(),
                       val message: String?=null, val objective: Objective=Objective.PURCHASE_LENGTH, val invalid: Map<String,String> = emptyMap())

private val Context.plannerPreferences by preferencesDataStore("planner_preferences")
private val letterKey = booleanPreferencesKey("letter_paper")
private val LocalDrafts=compositionLocalOf<Map<String,String>>{emptyMap()}

class PlannerModel(app: Application): AndroidViewModel(app) {
    private val db=ProjectDatabase.open(app)
    private val dao=db.projects()
    private val preferences=app.plannerPreferences
    val letterPaper=preferences.data.map { it[letterKey] ?: false }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),false)
    fun setLetterPaper(letter:Boolean) { viewModelScope.launch { preferences.edit{it[letterKey]=letter} } }
    private data class PendingProject(val project:Project,val drafts:Map<String,String>,val modified:Long)
    // Coalesce rapid edits per project; serialization and disk writes stay off the UI thread.
    private val writes=Channel<String>(Channel.UNLIMITED)
    private val queued=mutableSetOf<String>()
    private val pending=mutableMapOf<String,PendingProject?>()
    val projects=dao.all().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    private val _state=MutableStateFlow(EditorState())
    val state=_state.asStateFlow()
    private var calculation: Job?=null
    private val epoch=CalculationEpoch()
    init {
        viewModelScope.launch {
            for(projectId in writes) {
                queued.remove(projectId)
                val snapshot=pending[projectId]
                try {
                    withContext(Dispatchers.IO) {
                        if(snapshot==null) dao.delete(projectId)
                        else dao.put(StoredProject(projectId,snapshot.project.name,snapshot.modified,
                            ProjectJson.encode(snapshot.project),JSONObject(snapshot.drafts).toString()))
                    }
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { message(e.message ?: "Storage error") }
            }
        }
    }
    private fun enqueue(projectId:String) {
        if(queued.add(projectId)) writes.trySend(projectId)
    }
    private fun save(p: Project,drafts:Map<String,String> = _state.value.invalid) {
        pending[p.id]=PendingProject(p,drafts,System.currentTimeMillis())
        enqueue(p.id)
    }
    private suspend fun load(row:StoredProject):PendingProject? {
        if(pending.containsKey(row.id)) return pending[row.id]
        return withContext(Dispatchers.IO) {
            val p=ProjectJson.decode(row.snapshot)
            val drafts=JSONObject(row.drafts)
            PendingProject(p,drafts.keys().asSequence().associateWith{drafts.getString(it)},row.modified)
        }
    }
    fun messageResource(resource:Int) { message(getApplication<Application>().getString(resource)) }
    fun message(text: String?) { _state.update { it.copy(message=text) } }
    fun open(row: StoredProject) {
        cancel()
        val ticket=epoch.ticket()
        viewModelScope.launch {
            try {
                val latest=load(row) ?: return@launch
                if(epoch.current(ticket) && _state.value.project==null)
                    _state.value=EditorState(project=latest.project,invalid=latest.drafts)
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { message(e.message) }
        }
    }
    fun new(sample: Boolean) { cancel();val p=newProject(sample);_state.value=EditorState(project=p);save(p) }
    fun close() { cancel();_state.value=EditorState() }
    fun duplicate(row: StoredProject) {
        viewModelScope.launch {
            try {
                val latest=load(row) ?: return@launch
                val original=latest.project
                val name=original.name.codePoints().limit(113).toArray().let { String(it,0,it.size) }+" copy"
                save(original.copy(id=id(),name=name,revision=0),latest.drafts-"name")
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { message(e.message) }
        }
    }
    fun delete(row: StoredProject) { pending[row.id]=null;enqueue(row.id);cancel() }
    fun field(key:String, value:String, valid:Boolean, changed:(String)->Unit):Boolean {
        if(!valid) {
            val bytes=JSONObject(_state.value.invalid+(key to value)).toString().toByteArray(Charsets.UTF_8).size
            if(bytes>512*1024) { messageResource(R.string.ui_draft_too_large);return false }
            invalid(key,value);return true
        }
        val before=_state.value
        if(key in before.invalid) _state.update { it.copy(invalid=it.invalid-key) }
        changed(value)
        if(key in before.invalid && _state.value.project==before.project) before.project?.let { save(it) }
        return true
    }
    private fun invalid(key: String, value: String?) {
        val state=_state.value
        val drafts=if(value!=null) state.invalid+(key to value) else state.invalid-key
        if(drafts==state.invalid) return
        _state.update { it.copy(invalid=drafts, results=if(value!=null) emptyList() else it.results) }
        if(value!=null) cancel()
        state.project?.let { save(it,drafts) }
    }
    fun edit(transform:(Project)->Project) {
        val before=_state.value.project ?: return
        val next=transform(before)
        if(next==before) return
        cancel()
        val updated=next.copy(revision=before.revision+1)
        fun ids(p:Project):Set<String> = p.groups.flatMap { g->listOf(g.id)+g.parts.map{it.id}+g.stock.map{it.id} }.toSet()
        val removed=ids(before)-ids(updated)
        val removedKeys=removed.flatMap { prefix -> listOf("label","kerf","start","end","tail","length","quantity","qty","price").map { prefix+it } }.toSet()
        _state.update { state->state.copy(project=updated,results=emptyList(),message=null,
            invalid=state.invalid.filterKeys{it !in removedKeys}) }
        save(updated)
    }
    fun group(gid: String, f:(Group)->Group) = edit { p -> p.copy(groups=p.groups.map { if(it.id==gid) f(it) else it }) }
    fun objective(o:Objective) { cancel();_state.update { it.copy(objective=o,results=emptyList()) } }
    fun calculate() {
        val value=_state.value;val p=value.project ?: return
        val objective=value.objective
        if(value.invalid.isNotEmpty()) { messageResource(R.string.ui_correct_invalid);return }
        InputValidator.error(p,Mode.AVAILABLE,objective)?.let { message(it);return }
        cancel()
        _state.update { it.copy(running=true,results=emptyList(),message=null) }
        val ticket=epoch.ticket()
        calculation=viewModelScope.launch {
            val results=withContext(Dispatchers.Default) {
                val job=currentCoroutineContext()[Job]!!
                val opt=Solver.Options(cancelled={ !job.isActive })
                buildList {
                    add(Solver.solve(p,Mode.AVAILABLE,objective,opt))
                    if(p.groups.any { g -> g.stock.any { it.origin==Origin.EXISTING } } &&
                        p.groups.any { g -> g.stock.any { it.origin==Origin.PURCHASE } }) add(Solver.solve(p,Mode.PURCHASE_ONLY,objective,opt))
                }
            }
            if(epoch.current(ticket) && _state.value.project?.id==p.id && _state.value.project?.revision==p.revision && _state.value.objective==objective && _state.value.invalid.isEmpty()) {
                _state.update { it.copy(running=false,results=results) }
            }
        }
    }
    fun cancel() { epoch.invalidate();calculation?.cancel();calculation=null;_state.update { it.copy(running=false) } }
    fun restore(uri: Uri,onPreview:(Project)->Unit) {
        cancel()
        val ticket=epoch.ticket()
        viewModelScope.launch {
            try {
                val p=withContext(Dispatchers.IO) { getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    val data=input.readBounded(5*1024*1024)
                    ProjectJson.decode(data.strictUtf8(),true)
                } ?: error("Could not read backup") }
                if(epoch.current(ticket) && _state.value.project==null) onPreview(p)
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { message(e.message ?: "Restore failed") }
        }
    }
    fun acceptRestore(p:Project) { cancel();_state.value=EditorState(project=p);save(p) }
    fun export(uri:Uri,kind:String,plan:Plan?,snapshot:Project?,letter:Boolean=false) {
        val current=_state.value
        if(!canExport(current.project,snapshot,current.invalid.isNotEmpty(),current.objective,current.results,kind,plan)) {
            messageResource(R.string.ui_stale_request);return
        }
        val verifiedSnapshot=requireNotNull(snapshot)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val resolver=getApplication<Application>().contentResolver
                    resolver.openOutputStream(uri,"wt")?.use { stream ->
                        when(kind) {
                            "backup" -> stream.write(ProjectJson.encode(verifiedSnapshot).toByteArray(Charsets.UTF_8))
                            "csv" -> stream.write(Csv.plan(verifiedSnapshot,requireNotNull(plan)).toByteArray(Charsets.UTF_8))
                            "pdf" -> Reports.pdf(verifiedSnapshot,requireNotNull(plan),stream,letter)
                            else -> error("Unknown export")
                        }
                    } ?: error("Cannot open file")
                }
                messageResource(R.string.ui_file_saved)
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { message(e.message ?: "Export failed") }
        }
    }
}

@Composable private fun Planner(vm:PlannerModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val stored by vm.projects.collectAsStateWithLifecycle()
    var restore by remember { mutableStateOf<Project?>(null) }
    var delete by remember { mutableStateOf<StoredProject?>(null) }
    val restorePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri->vm.restore(uri){p->restore=p} } }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
        Text(stringResource(R.string.ui_linear_cut_planner),style=MaterialTheme.typography.headlineMedium)
        s.message?.let { Text(it,color=MaterialTheme.colorScheme.error);TextButton(onClick={vm.message(null)}) { Text(stringResource(R.string.ui_dismiss)) } }
        val project=s.project
        if(project==null) {
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick={vm.new(false)}){Text(stringResource(R.string.ui_new))}
                OutlinedButton(onClick={vm.new(true)}){Text(stringResource(R.string.ui_sample))}
                OutlinedButton(onClick={restorePicker.launch(arrayOf("application/json","text/plain"))}){Text(stringResource(R.string.ui_restore))}
            }
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(stored,key={it.id}) { row -> Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(row.name,style=MaterialTheme.typography.titleLarge)
                        FlowRow {
                            TextButton(onClick={vm.open(row)}){Text(stringResource(R.string.ui_open))}
                            TextButton(onClick={vm.duplicate(row)}){Text(stringResource(R.string.ui_duplicate))}
                            TextButton(onClick={delete=row}){Text(stringResource(R.string.ui_delete))}
                        }
                    }
                } }
            }
        } else key(project.id) { CompositionLocalProvider(LocalDrafts provides s.invalid) { Editor(vm,s,project) } }
    }
    restore?.let { p -> AlertDialog(onDismissRequest={restore=null},title={Text(stringResource(R.string.ui_restore_a_new_project))},text={Text(stringResource(R.string.ui_restore_summary,p.name,pluralStringResource(R.plurals.ui_count_groups,p.groups.size,p.groups.size),pluralStringResource(R.plurals.ui_count_pieces,p.groups.sumOf{g->g.parts.sumOf{it.quantity}},p.groups.sumOf{g->g.parts.sumOf{it.quantity}})))},confirmButton={TextButton(onClick={vm.acceptRestore(p);restore=null}){Text(stringResource(R.string.ui_restore))}},dismissButton={TextButton(onClick={restore=null}){Text(stringResource(R.string.ui_cancel))}}) }
    delete?.let { row -> AlertDialog(onDismissRequest={delete=null},title={Text(stringResource(R.string.ui_delete_project,row.name))},confirmButton={TextButton(onClick={vm.delete(row);delete=null}){Text(stringResource(R.string.ui_delete))}},dismissButton={TextButton(onClick={delete=null}){Text(stringResource(R.string.ui_cancel))}}) }
}

@Composable private fun ColumnScope.Editor(vm:PlannerModel,s:EditorState,p:Project) {
    var groupId by remember { mutableStateOf(p.groups.first().id) }
    var import by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf(false) }
    val paperLetter by vm.letterPaper.collectAsStateWithLifecycle()
    var letter by remember { mutableStateOf(paperLetter) }
    var exportPlan by remember { mutableStateOf<Plan?>(null) }
    var exportSnapshot by remember { mutableStateOf<Project?>(null) }
    val csv=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let { vm.export(it,"csv",exportPlan,exportSnapshot) } }
    val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let { vm.export(it,"pdf",exportPlan,exportSnapshot,letter) } }
    val backup=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.export(it,"backup",null,exportSnapshot) } }
    val g=p.groups.firstOrNull{it.id==groupId} ?: p.groups.first()
    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        TextButton(onClick={vm.close()}){Text(stringResource(R.string.ui_projects))}
        TextButton(enabled=s.invalid.isEmpty(),onClick={exportSnapshot=p;backup.launch("cut-project.json")}){Text(stringResource(R.string.ui_backup))}
    }
    LazyColumn(Modifier.weight(1f).testTag("editor"),verticalArrangement=Arrangement.spacedBy(8.dp)) {
      item("project-settings") {
        Field(vm,"name",p.name,stringResource(R.string.ui_project_name),{ it.isNotBlank() && it.codePointCount(0,it.length)<=120 }) { v->vm.edit { it.copy(name=v) } }
        Text(stringResource(R.string.ui_input_unit,p.unit.name))
        FlowRow {
            TextButton(enabled=s.invalid.isEmpty(),onClick={vm.edit{it.copy(unit=UnitKind.MM)}}){Text(stringResource(R.string.ui_mm))}
            TextButton(enabled=s.invalid.isEmpty(),onClick={vm.edit{it.copy(unit=UnitKind.INCH)}}){Text(stringResource(R.string.ui_inch))}
        }
        if(p.groups.any{gg->gg.stock.any{it.price!=null || s.invalid.containsKey(it.id+"price")}}) Text(stringResource(R.string.ui_currency_locked,p.currency.orEmpty()))
        else Field(vm,"currency",p.currency ?: "",stringResource(R.string.ui_currency_code),{v -> v.isEmpty() || runCatching { java.util.Currency.getInstance(v).defaultFractionDigits>=0 }.getOrDefault(false) }){v->vm.edit{it.copy(currency=v.ifEmpty{null})}}
        Text(stringResource(R.string.ui_material_groups),style=MaterialTheme.typography.titleMedium)
        for(material in p.groups) TextButton(modifier=Modifier.semantics{this.selected=material.id==g.id},onClick={groupId=material.id}){Text((if(material.id==g.id)"● " else "")+material.label)}
        FlowRow {
            TextButton(enabled=p.groups.size<20,onClick={val n=Group(id(),"New material",0,0,0,0,emptyList(),emptyList());vm.edit{it.copy(groups=it.groups+n)};groupId=n.id}){Text(stringResource(R.string.ui_add_group))}
            TextButton(enabled=p.groups.size>1,onClick={vm.edit{it.copy(groups=it.groups.filterNot{gg->gg.id==g.id})};groupId=p.groups.first{it.id!=g.id}.id}){Text(stringResource(R.string.ui_remove_group))}
        }
      }
      item("group-settings-"+g.id) {
        key(g.id,p.unit) {
            Field(vm,g.id+"label",g.label,stringResource(R.string.ui_group_name),{it.isNotBlank() && it.codePointCount(0,it.length)<=100}){v->vm.group(g.id){it.copy(label=v)}}
            Dimension(vm,g.id+"kerf",g.kerf,p.unit,stringResource(R.string.ui_blade_kerf),true){v->vm.group(g.id){it.copy(kerf=v)}}
            Dimension(vm,g.id+"start",g.startTrim,p.unit,stringResource(R.string.ui_start_trim),true){v->vm.group(g.id){it.copy(startTrim=v)}}
            Dimension(vm,g.id+"end",g.endTrim,p.unit,stringResource(R.string.ui_end_trim),true){v->vm.group(g.id){it.copy(endTrim=v)}}
            Dimension(vm,g.id+"tail",g.threshold,p.unit,stringResource(R.string.ui_reuse_threshold),true){v->vm.group(g.id){it.copy(threshold=v)}}
            Text(stringResource(R.string.ui_each_piece_reserves_one_kerf_trims_include_their_b),style=MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.ui_parts),style=MaterialTheme.typography.titleLarge)
        }
      }
      itemsIndexed(g.parts,key={_,r->"part-"+r.id}) { index,r -> key(g.id,p.unit) {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.ui_part_row,index+1),style=MaterialTheme.typography.titleMedium)
                    Field(vm,r.id+"label",r.label,stringResource(R.string.ui_part_label),{it.codePointCount(0,it.length)<=100}){v->vm.group(g.id){gg->gg.copy(parts=gg.parts.map{if(it.id==r.id)it.copy(label=v)else it})}}
                    Dimension(vm,r.id+"length",r.length,p.unit,stringResource(R.string.ui_finished_length),false){v->vm.group(g.id){gg->gg.copy(parts=gg.parts.map{if(it.id==r.id)it.copy(length=v)else it})}}
                    Field(vm,r.id+"quantity",r.quantity.toString(),stringResource(R.string.ui_quantity),{(it.toIntOrNull()?.let { n -> n in 1..500 && p.groups.sumOf{gg->gg.parts.sumOf{it.quantity}} - r.quantity + n <= 500 } == true)}){v->vm.group(g.id){gg->gg.copy(parts=gg.parts.map{if(it.id==r.id)it.copy(quantity=v.toInt())else it})}}
                    FlowRow {
                        TextButton(enabled=index>0,onClick={vm.group(g.id){gg->gg.copy(parts=gg.parts.toMutableList().apply{add(index-1,removeAt(index))})}}){Text(stringResource(R.string.ui_move_up))}
                        TextButton(enabled=index<g.parts.lastIndex,onClick={vm.group(g.id){gg->gg.copy(parts=gg.parts.toMutableList().apply{add(index+1,removeAt(index))})}}){Text(stringResource(R.string.ui_move_down))}
                    }
                    FlowRow {
                        TextButton(enabled=p.groups.sumOf{gg->gg.parts.sumOf{it.quantity}}+r.quantity<=500,onClick={vm.group(g.id){it.copy(parts=it.parts+r.copy(id=id()))}}){Text(stringResource(R.string.ui_duplicate))}
                        TextButton(onClick={vm.group(g.id){it.copy(parts=it.parts.filterNot{rr->rr.id==r.id})}}){Text(stringResource(R.string.ui_remove))}
                    }
                } }
            } }
      item("part-actions-"+g.id) {
            FlowRow {
                TextButton(enabled=p.groups.sumOf{gg->gg.parts.sumOf{it.quantity}}<500,onClick={vm.group(g.id){it.copy(parts=it.parts+PartRow(id(),"",1000*MM,1))}}){Text(stringResource(R.string.ui_add_part))}
                TextButton(onClick={import=true}){Text(stringResource(R.string.ui_csv_paste))}
            }
            Text(stringResource(R.string.ui_stock),style=MaterialTheme.typography.titleLarge)
      }
      items(g.stock,key={r->"stock-"+r.id}) { r -> key(g.id,p.unit) {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(r.origin.label())
                    Field(vm,r.id+"label",r.label,stringResource(R.string.ui_stock_label),{it.codePointCount(0,it.length)<=100}){v->vm.group(g.id){gg->gg.copy(stock=gg.stock.map{if(it.id==r.id)it.copy(label=v)else it})}}
                    Dimension(vm,r.id+"length",r.length,p.unit,stringResource(R.string.ui_stock_length),false){v->vm.group(g.id){gg->gg.copy(stock=gg.stock.map{if(it.id==r.id)it.copy(length=v)else it})}}
                    Field(vm,r.id+"qty",r.quantity?.toString() ?: "",if(r.origin==Origin.PURCHASE)stringResource(R.string.ui_stock_maximum) else stringResource(R.string.ui_available_count),{(r.origin==Origin.PURCHASE && it.isEmpty())||(it.toIntOrNull()?.let { n -> n in 1..500 } == true)}){v->vm.group(g.id){gg->gg.copy(stock=gg.stock.map{if(it.id==r.id)it.copy(quantity=v.toIntOrNull())else it})}}
                    if(r.origin==Origin.PURCHASE && p.currency!=null && !s.invalid.containsKey("currency")) {
                        val currency=requireNotNull(p.currency)
                        val sep=DecimalFormatSymbols.getInstance().decimalSeparator
                        Field(vm,r.id+"price",r.price?.let{Money.display(it,currency).replace('.',sep)} ?: "",stringResource(R.string.ui_bar_price,currency),
                            {it.isEmpty() || runCatching { Money.parse(it,currency,sep) }.isSuccess}){v->vm.group(g.id){gg->
                              gg.copy(stock=gg.stock.map{if(it.id==r.id)it.copy(price=v.takeIf(String::isNotEmpty)?.let{Money.parse(it,currency,sep)})else it})}}
                    }
                    TextButton(onClick={vm.group(g.id){it.copy(stock=it.stock.filterNot{ss->ss.id==r.id})}}){Text(stringResource(R.string.ui_remove_stock))}
                } }
            } }
      item("stock-actions-"+g.id) {
            FlowRow {
                TextButton(enabled=p.groups.sumOf{it.stock.size}<200,onClick={vm.group(g.id){it.copy(stock=it.stock+StockRow(id(),"",6000*MM,Origin.EXISTING,1))}}){Text(stringResource(R.string.ui_add_existing))}
                TextButton(enabled=p.groups.sumOf{it.stock.size}<200,onClick={vm.group(g.id){it.copy(stock=it.stock+StockRow(id(),"",6000*MM,Origin.PURCHASE,null))}}){Text(stringResource(R.string.ui_add_purchase))}
            }
        }
      item("calculate") {
        Text(stringResource(R.string.ui_current_objective,s.objective.label()))
        FlowRow {
            TextButton(onClick={vm.objective(Objective.PURCHASE_LENGTH)}){Text(stringResource(R.string.ui_purchase_length))}
            TextButton(enabled=p.groups.none{gg->gg.stock.any{it.origin==Origin.PURCHASE && it.price==null}},onClick={vm.objective(Objective.PURCHASE_COST)}){Text(stringResource(R.string.ui_purchase_cost))}
        }
        if(s.invalid.isNotEmpty()) Text(pluralStringResource(R.plurals.ui_invalid_draft_count,s.invalid.size,s.invalid.size),color=MaterialTheme.colorScheme.error)
        if(s.running) { LinearProgressIndicator(Modifier.fillMaxWidth());Button(onClick={vm.cancel()}){Text(stringResource(R.string.ui_cancel))} }
        else Button(enabled=s.invalid.isEmpty(),onClick={vm.calculate();selected=0}){Text(stringResource(R.string.ui_calculate))}
      }
        if(s.results.isNotEmpty()) {
          item("result-selector") {
            Text(stringResource(R.string.ui_results),style=MaterialTheme.typography.titleLarge)
            for((i,result) in s.results.withIndex()) {
                val isSelected=selected==i
                TextButton(modifier=Modifier.semantics{this.selected=isSelected},onClick={selected=i}){Text(stringResource(R.string.ui_mode_status,(result.plan?.mode ?: if(i==0)Mode.AVAILABLE else Mode.PURCHASE_ONLY).label(),result.outcome.label()))}
            }
          }
            val result=s.results[selected.coerceIn(0,s.results.lastIndex)]
            val plan=result.plan
            if(plan!=null) {
                val complete=plan.outcome in listOf(Outcome.OPTIMAL,Outcome.COMPLETE_BEST_FOUND)
                fun dim(value:Long):String {
                    val shown=Lengths.display(value,p.unit)
                    return shown+" "+p.unit.name.lowercase()+(if(shown.startsWith("≈")) " (${Lengths.exactMm(value)} mm exact)" else "")
                }
              item("result-summary") {
                Text(plan.outcome.label(),style=MaterialTheme.typography.titleMedium)
                val total=plan.totals
                val price=total.cost?.let { cost->p.currency?.let { currency->Money.display(cost,currency)+" "+currency } ?: "$cost minor units" } ?: stringResource(R.string.ui_unknown)
                Text(stringResource(R.string.ui_purchase_summary,dim(total.purchased),price))
                if(s.results.size==2 && s.results.all{it.outcome in setOf(Outcome.OPTIMAL,Outcome.COMPLETE_BEST_FOUND)}) {
                    val a=s.results[0].plan!!.totals;val b=s.results[1].plan!!.totals
                    Text(stringResource(R.string.ui_purchase_compare,dim(a.purchased),dim(b.purchased)))
                    if(a.cost!=null && b.cost!=null && p.currency!=null) Text(stringResource(R.string.ui_cost_compare,Money.display(a.cost!!,p.currency!!),Money.display(b.cost!!,p.currency!!),p.currency!!))
                }
                Text(stringResource(R.string.ui_finished_summary,dim(total.finished),pluralStringResource(R.plurals.ui_count_bars,total.count,total.count)))
                Text(stringResource(R.string.ui_gross_stock,dim(total.gross)))
                if(total.gross>0) Text(stringResource(R.string.ui_yield,total.finished.toBigDecimal().multiply(100.toBigDecimal()).divide(total.gross.toBigDecimal(),2,java.math.RoundingMode.HALF_UP).toPlainString()))
                Text(stringResource(R.string.ui_loss_summary,dim(total.kerf),dim(total.trim),dim(total.reusable),dim(total.scrap)))
              }
                for((mg,gp) in p.groups.zip(plan.groups)) {
                  item("result-group-"+mg.id) {
                    Text(mg.label,style=MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.ui_unassigned_count,gp.unassigned.size))
                    for((stockId,bars) in gp.bars.groupBy{it.stockId}) {
                        val stock=mg.stock.first{it.id==stockId}
                        Text(stringResource(R.string.ui_stock_summary,stock.origin.label(),bars.size,dim(stock.length),stock.label))
                    }
                    if(gp.unassigned.isNotEmpty()) Text(gp.unassigned.joinToString(" · "){ pc -> val row=mg.parts.first{it.id==pc.rowId}; "${row.label} #${pc.ordinal}: ${dim(row.length)}" })
                  }
                    items(gp.bars,key={b->"bar-"+mg.id.length+":"+mg.id+b.stockId.length+":"+b.stockId+":"+b.ordinal}) { b ->
                        val stock=mg.stock.first{it.id==b.stockId}
                        Text(stringResource(R.string.ui_bar_summary,stock.label,b.ordinal,dim(stock.length)))
                        CutDiagram(mg,b,stock)
                        Text(b.pieces.joinToString(" · "){pc-> val r=mg.parts.first{it.id==pc.rowId};"${r.label} #${pc.ordinal}: ${dim(r.length)}"})
                        Text(stringResource(R.string.ui_bar_loss,Lengths.exactMm(b.kerf),Lengths.exactMm(b.trim),Lengths.exactMm(b.remainder),b.tail.label()))
                    }
                }
              item("export-actions") {
                FlowRow {
                    TextButton(enabled=complete,onClick={exportSnapshot=p;exportPlan=plan;csv.launch("cut-plan.csv")}){Text(stringResource(R.string.ui_csv_export))}
                    TextButton(enabled=complete,onClick={exportSnapshot=p;exportPlan=plan;letter=paperLetter;preview=true}){Text(stringResource(R.string.ui_pdf_preview))}
                }
              }
            } else item("result-error") { Text(result.error ?: result.outcome.label()) }
        }
    }
    if(import) ImportDialog(p.unit,500-p.groups.sumOf{gg->gg.parts.sumOf{it.quantity}},onDismiss={import=false},onCommit={rows->if(p.groups.sumOf{gg->gg.parts.sumOf{it.quantity}}+rows.sumOf{it.quantity}<=500) {vm.group(g.id){it.copy(parts=it.parts+rows)};import=false} else vm.messageResource(R.string.ui_max_pieces)})
    if(preview) {
        val snapshot=exportSnapshot;val plan=exportPlan
        if(snapshot!=null && plan!=null) AlertDialog(onDismissRequest={preview=false},title={Text(stringResource(R.string.ui_workshop_report_preview))},text={
            Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState())) {
                PdfPreview(snapshot,plan,letter)
                Text(Reports.summary(snapshot,plan).joinToString("\n"))
                LabeledCheckbox(letter,{letter=it;vm.setLetterPaper(it)},stringResource(R.string.ui_letter_paper_unchecked_a4))
            }
        },confirmButton={TextButton(onClick={preview=false;pdf.launch("cut-plan.pdf")}){Text(stringResource(R.string.ui_save_pdf))}},dismissButton={TextButton(onClick={preview=false}){Text(stringResource(R.string.ui_cancel))}})
    }
}


@Composable private fun Origin.label()=stringResource(if(this==Origin.EXISTING) R.string.ui_origin_existing else R.string.ui_origin_purchase)
@Composable private fun Mode.label()=stringResource(if(this==Mode.AVAILABLE) R.string.ui_mode_available else R.string.ui_mode_purchase)
@Composable private fun Objective.label()=stringResource(if(this==Objective.PURCHASE_LENGTH) R.string.ui_purchase_length else R.string.ui_purchase_cost)
@Composable private fun Tail.label()=stringResource(when(this){Tail.NONE->R.string.ui_tail_none;Tail.REUSABLE->R.string.ui_tail_reusable;Tail.SCRAP->R.string.ui_tail_scrap})
@Composable private fun Outcome.label()=stringResource(when(this){
    Outcome.OPTIMAL->R.string.ui_proven_optimal
    Outcome.COMPLETE_BEST_FOUND->R.string.ui_best_plan_found
    Outcome.INFEASIBLE_PROVEN->R.string.ui_infeasible
    Outcome.SEARCH_INCOMPLETE->R.string.ui_search_incomplete
    Outcome.CANCELLED->R.string.ui_status_cancelled
    Outcome.INVALID_INPUT->R.string.ui_status_invalid_input
    Outcome.INTERNAL_ERROR->R.string.ui_status_internal_error
})

@Composable private fun Field(vm:PlannerModel,key:String,value:String,label:String,valid:(String)->Boolean,changed:(String)->Unit) {
    val draft=LocalDrafts.current[key]
    var raw by remember(key,value,draft){mutableStateOf(draft ?: value)}
    val error=draft!=null
    OutlinedTextField(value=raw,onValueChange={ if(it.length>4096) vm.messageResource(R.string.ui_field_too_long) else {val ok=valid(it);if(vm.field(key,it,ok,changed)) raw=it} },label={Text(label)},isError=error,
        supportingText=if(error){{ Text(stringResource(R.string.ui_invalid_value)) }}else null,modifier=Modifier.fillMaxWidth(),singleLine=true)
}
@Composable private fun Dimension(vm:PlannerModel,key:String,value:Long,unit:UnitKind,label:String,zero:Boolean,changed:(Long)->Unit) {
    val display=Lengths.display(value,unit);val sep=DecimalFormatSymbols.getInstance().decimalSeparator
    val rendered=display.replace('.',sep)
    Field(vm,key,rendered,"$label (${unit.name.lowercase()})",{v->runCatching { Lengths.parse(v,unit,sep).let{zero||it>0} }.getOrDefault(false)}){changed(Lengths.parse(it,unit,sep))}
    if(display.startsWith("≈")) Text(stringResource(R.string.ui_exact_mm,Lengths.exactMm(value)),style=MaterialTheme.typography.bodySmall)
}
@Composable private fun CutDiagram(g:Group,b:Bar,s:StockRow) {
    val part=MaterialTheme.colorScheme.primary;val tail=MaterialTheme.colorScheme.tertiary
    val description=stringResource(R.string.ui_cut_diagram_description)
    Canvas(Modifier.fillMaxWidth().height(24.dp).semantics{contentDescription=description}) {
        var x=0f
        fun draw(l:Long,c:Color){val w=(l.toDouble()/s.length*size.width).toFloat();drawRect(c,Offset(x,0f),Size(w,size.height));x+=w}
        draw(g.startTrim,Color.Gray)
        for(pc in b.pieces) {draw(g.parts.first{it.id==pc.rowId}.length,part);draw(if(b.kerf==0L)0 else g.kerf,Color.Black)}
        draw(g.endTrim,Color.Gray);draw(b.remainder,tail)
    }
}

@Composable private fun LabeledCheckbox(checked:Boolean, changed:(Boolean)->Unit,label:String) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(checked,role=Role.Checkbox,onValueChange=changed),
        verticalAlignment=Alignment.CenterVertically) {
        Checkbox(checked=checked,onCheckedChange=null)
        Text(label,Modifier.padding(start=8.dp))
    }
}

private data class ImportRequest(val text:String,val delimiter:Char,val header:Boolean,val label:String,val length:String,val quantity:String)
@Composable private fun ImportDialog(unit:UnitKind,remainingPieces:Int,onDismiss:()->Unit,onCommit:(List<PartRow>)->Unit) {
    var text by remember{mutableStateOf("label,length,quantity\n")}
    var parsed by remember { mutableStateOf<PartImport.Preview?>(null) }
    var tsv by remember { mutableStateOf(false) }
    var header by remember { mutableStateOf(true) }
    var labelColumn by remember { mutableStateOf("1") }
    var lengthColumn by remember { mutableStateOf("2") }
    var quantityColumn by remember { mutableStateOf("3") }
    var request by remember { mutableStateOf<ImportRequest?>(null) }
    var parsing by remember { mutableStateOf(false) }
    var editEpoch by remember { mutableIntStateOf(0) }
    fun reset() { editEpoch++;request=null;parsed=null;parsing=false }
    LaunchedEffect(request) {
        val input=request ?: return@LaunchedEffect
        val result=withContext(Dispatchers.Default) {
            runCatching {
                Csv.parts(input.text,unit,input.delimiter,PartImport.Mapping(input.label.takeIf{it.isNotBlank()}?.toInt()?.minus(1),input.length.toInt()-1,input.quantity.toInt()-1),input.header)
            }.getOrElse{PartImport.Preview(emptyList(),listOf(it.message?:"Malformed CSV"))}
        }
        if(request==input) { parsed=result;parsing=false;request=null }
    }
    val context=androidx.compose.ui.platform.LocalContext.current
    val scope=rememberCoroutineScope()
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->uri?.let{
        reset()
        val readEpoch=editEpoch
        scope.launch {
            runCatching{withContext(Dispatchers.IO){context.contentResolver.openInputStream(uri)?.use{input->val bytes=input.readBounded(1024*1024);require(bytes.size<=1024*1024);bytes.strictUtf8()} ?: error("Cannot open file")}}
                .onSuccess{v->if(editEpoch==readEpoch){reset();text=v}}.onFailure{e->if(editEpoch==readEpoch)parsed=PartImport.Preview(emptyList(),listOf(e.message?:"Read failed"))}
        }
    }}
    AlertDialog(onDismissRequest=onDismiss,title={Text(stringResource(R.string.ui_import_parts,unit.name))},text={
        LazyColumn(Modifier.heightIn(max=480.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
          item {
            TextButton(onClick={picker.launch(arrayOf("text/*","application/octet-stream"))}){Text(stringResource(R.string.ui_choose_a_file))}
            LabeledCheckbox(tsv,{tsv=it;reset()},stringResource(R.string.ui_tab_separated))
            OutlinedTextField(value=text,onValueChange={if(it.length<=1024*1024){text=it;reset()}},label={Text(stringResource(R.string.ui_paste_label_length_quantity))},maxLines=6)
            LabeledCheckbox(header,{header=it;reset()},stringResource(R.string.ui_first_row_header))
            Text(stringResource(R.string.ui_mapping_help))
            OutlinedTextField(value=labelColumn,onValueChange={labelColumn=it.take(3);reset()},label={Text(stringResource(R.string.ui_label_column))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            OutlinedTextField(value=lengthColumn,onValueChange={lengthColumn=it.take(3);reset()},label={Text(stringResource(R.string.ui_length_column))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            OutlinedTextField(value=quantityColumn,onValueChange={quantityColumn=it.take(3);reset()},label={Text(stringResource(R.string.ui_quantity_column))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            Button(enabled=!parsing,onClick={editEpoch++;parsed=null;parsing=true;request=ImportRequest(text,if(tsv)'\t' else ',',header,labelColumn,lengthColumn,quantityColumn)}){Text(stringResource(R.string.ui_preview))}
            if(parsing) LinearProgressIndicator(Modifier.fillMaxWidth())
          }
            parsed?.let { result ->
                item {
                    Text(stringResource(R.string.ui_import_count,pluralStringResource(R.plurals.ui_count_rows,result.rows.size,result.rows.size),pluralStringResource(R.plurals.ui_count_pieces,result.rows.sumOf{it.quantity},result.rows.sumOf{it.quantity})))
                    if(result.rows.sumOf{it.quantity}>remainingPieces)
                        Text(pluralStringResource(R.plurals.ui_import_remaining,remainingPieces,remainingPieces),color=MaterialTheme.colorScheme.error)
                }
                items(result.errors) { Text(it,color=MaterialTheme.colorScheme.error) }
                items(result.rows,key={it.id}) { Text("${it.label}: ${Lengths.display(it.length,unit)} × ${it.quantity}") }
            }
        }
    },confirmButton={ TextButton(enabled=parsed?.let{it.errors.isEmpty()&&it.rows.isNotEmpty()&&it.rows.sumOf{r->r.quantity}<=remainingPieces}==true,onClick={onCommit(parsed!!.rows)}){Text(stringResource(R.string.ui_import))} },
        dismissButton={TextButton(onClick=onDismiss){Text(stringResource(R.string.ui_cancel))}})
}

private data class RenderedPage(val bitmap: android.graphics.Bitmap, val page: Int, val pages:Int)
@Composable private fun PdfPreview(p:Project,plan:Plan,letter:Boolean) {
    val context=androidx.compose.ui.platform.LocalContext.current
    var index by remember(letter){mutableIntStateOf(0)}
    val result by produceState<kotlin.Result<RenderedPage>?>(null,p.id,p.revision,plan.mode,plan.objective,letter,index) {
        value=null
        value=withContext(Dispatchers.IO) {
            runCatching {
                val file=java.io.File.createTempFile("cut-preview-", ".pdf",context.cacheDir)
                try {
                    file.outputStream().use{Reports.pdf(p,plan,it,letter)}
                    val descriptor=android.os.ParcelFileDescriptor.open(file,android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                    val renderer=try{android.graphics.pdf.PdfRenderer(descriptor)}catch(e:Exception){descriptor.close();throw e}
                    renderer.use { r->
                        val pageIndex=index.coerceIn(0,r.pageCount-1)
                        r.openPage(pageIndex).use { page->
                            val bitmap=android.graphics.Bitmap.createBitmap(page.width,page.height,android.graphics.Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            RenderedPage(bitmap,pageIndex,r.pageCount)
                        }
                    }
                } finally {file.delete()}
            }
        }
    }
    val page=result?.getOrNull()
    when {
        page!=null -> {
            Image(page.bitmap.asImageBitmap(),contentDescription=stringResource(R.string.ui_pdf_page_description,page.page+1,page.pages),modifier=Modifier.fillMaxWidth().heightIn(max=380.dp))
            FlowRow {
                TextButton(enabled=page.page>0,onClick={index=page.page-1}){Text(stringResource(R.string.ui_previous_page))}
                Text("${page.page+1}/${page.pages}")
                TextButton(enabled=page.page+1<page.pages,onClick={index=page.page+1}){Text(stringResource(R.string.ui_next_page))}
            }
        }
        result==null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        else -> Text(stringResource(R.string.ui_preview_unavailable,result?.exceptionOrNull()?.message.orEmpty()),color=MaterialTheme.colorScheme.error)
    }
}
