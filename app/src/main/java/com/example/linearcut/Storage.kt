package com.example.linearcut

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.example.linearcut.solver.Group
import com.example.linearcut.solver.InputValidator
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.Outcome
import com.example.linearcut.solver.PartImport
import com.example.linearcut.solver.PartRow
import com.example.linearcut.solver.Plan
import com.example.linearcut.solver.PlanValidator
import com.example.linearcut.solver.Project
import com.example.linearcut.solver.StockRow
import com.example.linearcut.solver.UnitKind
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

internal fun id() = UUID.randomUUID().toString()

// An aggregate snapshot is one row, so replacing the project is atomic.
@Entity(tableName = "projects")
data class StoredProject(
    @PrimaryKey val id: String,
    val name: String,
    val modified: Long,
    val snapshot: String,
    val drafts: String = "{}"
)

@Dao interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY modified DESC, id")
    fun all(): Flow<List<StoredProject>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun get(id: String): StoredProject?

    @Upsert suspend fun put(project: StoredProject)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [StoredProject::class], version = 1, exportSchema = true)
abstract class ProjectDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    companion object {
        fun open(context: Context): ProjectDatabase =
            Room.databaseBuilder(context.applicationContext, ProjectDatabase::class.java, "projects.db").build()
    }
}

internal object ProjectJson {
    fun encode(p: Project): String = JSONObject().apply {
        put("schema", 1)
        put("id", p.id)
        put("name", p.name)
        put("unit", p.unit.name)
        put("currency", p.currency ?: JSONObject.NULL)
        put("revision", p.revision)
        put(
            "groups",
            JSONArray(
                p.groups.map { g ->
                    JSONObject().apply {
                        put("id", g.id)
                        put("label", g.label)
                        put("kerfNm", g.kerf)
                        put("startTrimNm", g.startTrim)
                        put("endTrimNm", g.endTrim)
                        put("reuseThresholdNm", g.threshold)
                        put(
                            "parts",
                            JSONArray(
                                g.parts.map { row ->
                                    JSONObject().apply {
                                        put("id", row.id)
                                        put("label", row.label)
                                        put("lengthNm", row.length)
                                        put("quantity", row.quantity)
                                    }
                                }
                            )
                        )
                        put(
                            "stock",
                            JSONArray(
                                g.stock.map { s ->
                                    JSONObject().apply {
                                        put("id", s.id)
                                        put("label", s.label)
                                        put("lengthNm", s.length)
                                        put("origin", s.origin.name)
                                        put("maxQuantity", s.quantity ?: JSONObject.NULL)
                                        put("priceMinor", s.price ?: JSONObject.NULL)
                                    }
                                }
                            )
                        )
                    }
                }
            )
        )
    }.toString()

    private fun JSONObject.string(k: String): String = get(k) as? String ?: error("Invalid $k")
    private fun JSONObject.integer(k: String): Long = when (val v = get(k)) {
        is Int -> v.toLong()
        is Long -> v
        else -> error("Invalid integer $k")
    }
    private fun JSONObject.int(k: String): Int = Math.toIntExact(integer(k))
    private fun <T> JSONArray.mapObjects(max: Int, transform: (JSONObject) -> T): List<T> {
        require(length() <= max) { "Too many rows" }
        return List(length()) { transform(getJSONObject(it)) }
    }
    fun decode(text: String, restore: Boolean = false): Project {
        require(text.toByteArray(Charsets.UTF_8).size <= 5 * 1024 * 1024) { "Backup too large" }
        val root = JSONObject(text)
        require(root.integer("schema") == 1L) { "Unknown backup schema" }
        val project = Project(
            root.string("id"),
            root.string("name"),
            UnitKind.valueOf(root.string("unit")),
            if (root.isNull("currency")) null else root.string("currency"),
            root.integer("revision"),
            root.getJSONArray("groups").mapObjects(20) { g ->
                Group(
                    g.string("id"),
                    g.string("label"),
                    g.integer("kerfNm"),
                    g.integer("startTrimNm"),
                    g.integer("endTrimNm"),
                    g.integer("reuseThresholdNm"),
                    g.getJSONArray("parts").mapObjects(500) { r ->
                        PartRow(r.string("id"), r.string("label"), r.integer("lengthNm"), r.int("quantity"))
                    },
                    g.getJSONArray("stock").mapObjects(200) { s ->
                        StockRow(
                            s.string("id"),
                            s.string("label"),
                            s.integer("lengthNm"),
                            Origin.valueOf(s.string("origin")),
                            if (s.isNull("maxQuantity")) null else s.int("maxQuantity"),
                            if (s.isNull("priceMinor")) null else s.integer("priceMinor")
                        )
                    }
                )
            }
        )
        if (restore) {
            InputValidator.structuralError(project)?.let { error(it) }
            return project.copy(id = id(), revision = 0)
        }
        return project
    }
}

internal fun newProject(sample: Boolean): Project {
    val material = Group(
        id(),
        if (sample) "Steel profile" else "New material",
        3 * MM,
        0,
        0,
        300 * MM,
        if (sample) {
            listOf(
                PartRow(id(), "A", 2400 * MM, 1),
                PartRow(id(), "B", 1800 * MM, 1),
                PartRow(id(), "C", 1500 * MM, 1)
            )
        } else {
            emptyList()
        },
        if (sample) listOf(StockRow(id(), "6 m bar", 6000 * MM, Origin.PURCHASE, null, 1200)) else emptyList()
    )
    return Project(
        id(),
        if (sample) "Sample cutting job" else "Untitled project",
        UnitKind.MM,
        "USD",
        0,
        listOf(material)
    )
}

internal object Csv {
    fun parts(
        text: String,
        unit: UnitKind,
        delimiter: Char = ',',
        mapping: PartImport.Mapping? = null,
        header: Boolean = true,
        decimalSeparator: Char = '.'
    ): PartImport.Preview = PartImport.parts(text, unit, delimiter, mapping, header, decimalSeparator)

    private fun safe(s: String): String {
        val first = s.trimStart { it == ' ' || (it.isWhitespace() && it !in listOf('\t', '\r', '\n')) }.firstOrNull()
        val protected = if (first in listOf('=', '+', '-', '@', '\t', '\r', '\n')) "'$s" else s
        return "\"${protected.replace("\"","\"\"")}\""
    }
    fun plan(p: Project, plan: Plan): String {
        require(
            plan.outcome in listOf(
                Outcome.OPTIMAL,
                Outcome.COMPLETE_BEST_FOUND
            ) && PlanValidator.validate(p, plan) == null
        ) {
            "Export requires a complete verified plan"
        }
        return buildString {
            appendLine(
                "schema,project_id,project,revision,mode,objective,status,group_id,group,stock_id,stock_ordinal,origin,stock_length_nm,part_id,part_label,part_ordinal,sequence,part_length_nm,bar_kerf_nm,bar_trim_nm,bar_remainder_nm,tail"
            )
            for ((g, gp) in p.groups.zip(plan.groups)) {
                for (b in gp.bars) {
                    val s = g.stock.first { it.id == b.stockId }
                    for ((i, piece) in b.pieces.withIndex()) {
                        val r = g.parts.first { it.id == piece.rowId }
                        appendLine(
                            listOf(
                                "1",
                                safe(
                                    p.id
                                ),
                                safe(
                                    p.name
                                ),
                                p.revision, plan.mode, plan.objective, plan.outcome,
                                safe(
                                    g.id
                                ),
                                safe(g.label), safe(s.id), b.ordinal, s.origin.name, s.length, safe(r.id),
                                safe(r.label), piece.ordinal, i + 1, r.length, b.kerf, b.trim, b.remainder, b.tail.name
                            ).joinToString(",")
                        )
                    }
                }
            }
        }
    }
}

internal fun java.io.InputStream.readBounded(limit: Int): ByteArray {
    val buffer = ByteArray(8192)
    val output = java.io.ByteArrayOutputStream()
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        require(output.size() <= limit - count) { "Input too large" }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

internal fun ByteArray.strictUtf8(): String = Charsets.UTF_8.newDecoder()
    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
    .decode(java.nio.ByteBuffer.wrap(this)).toString()
