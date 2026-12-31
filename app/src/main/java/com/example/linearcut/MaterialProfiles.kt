package com.example.linearcut

import com.example.linearcut.solver.Group
import com.example.linearcut.solver.MAX_LENGTH
import com.example.linearcut.solver.MM
import com.example.linearcut.solver.Origin
import com.example.linearcut.solver.StockRow
import org.json.JSONArray
import org.json.JSONObject

/**
 * A reusable material definition, not a stock inventory or a project. All dimensions
 * are stored exactly in nanometres independently of a project's display unit.
 */
internal data class MaterialProfile(
    val id: String,
    val name: String,
    val material: String,
    val kerf: Long,
    val startTrim: Long,
    val endTrim: Long,
    val threshold: Long,
    val purchaseLengths: List<Long>
) {
    fun valid(): Boolean = id.isNotBlank() && id.length <= 100 &&
        validName(name) && validName(material) &&
        listOf(kerf, startTrim, endTrim, threshold).all { it in 0L..MAX_LENGTH } &&
        purchaseLengths.size <= 200 && purchaseLengths.distinct() == purchaseLengths &&
        purchaseLengths.all { it in 1L..MAX_LENGTH }

    /** Preserve existing stock rows, limits, prices, and all parts; add only missing purchase lengths. */
    fun applyTo(group: Group, newId: () -> String): Group {
        require(valid())
        val existing = group.stock.filter { it.origin == Origin.PURCHASE }.map { it.length }.toSet()
        val additional = purchaseLengths.filterNot { it in existing }.map {
            StockRow(newId(), "", it, Origin.PURCHASE, null, null)
        }
        return group.copy(
            label = material,
            kerf = kerf,
            startTrim = startTrim,
            endTrim = endTrim,
            threshold = threshold,
            stock = group.stock + additional
        )
    }

    /** A new project group contains a copy of the template, never an inventory. */
    fun newGroup(newId: () -> String): Group =
        applyTo(Group(newId(), material, 0, 0, 0, 0, emptyList(), emptyList()), newId)

    companion object {
        fun validName(name: String): Boolean = name.isNotBlank() && name.codePointCount(0, name.length) <= 100
        fun fromGroup(id: String, name: String, group: Group): MaterialProfile = MaterialProfile(
            id,
            name.trim(),
            group.label,
            group.kerf,
            group.startTrim,
            group.endTrim,
            group.threshold,
            group.stock.filter {
                it.origin == Origin.PURCHASE
            }.map { it.length }.distinct()
        ).also { require(it.valid()) }
    }
}

/** The library editor uses exact millimetres, including sub-micron values from inch projects. */
internal fun parseProfileMm(raw: String): Long {
    val text = raw.trim()
    require(Regex("""\d+(?:[.,]\d{1,6})?""").matches(text))
    return text.replace(',', '.').toBigDecimal().multiply(MM.toBigDecimal())
        .longValueExact().also { require(it in 0L..MAX_LENGTH) }
}

internal const val MAX_PROFILES = 100

internal object MaterialProfileJson {
    fun encode(profiles: List<MaterialProfile>): String {
        require(validLibrary(profiles))
        return JSONObject().put("schema", 1).put(
            "profiles",
            JSONArray(
                profiles.map { p ->
                    JSONObject().put("id", p.id).put("name", p.name).put("material", p.material)
                        .put("kerfNm", p.kerf).put("startTrimNm", p.startTrim).put("endTrimNm", p.endTrim)
                        .put("thresholdNm", p.threshold).put("purchaseLengthsNm", JSONArray(p.purchaseLengths))
                }
            )
        ).toString()
    }
    fun decode(text: String): List<MaterialProfile> {
        require(text.length <= 1_000_000)
        val root = JSONObject(text)
        require(integer(root.get("schema")) == 1L)
        val rows = root.getJSONArray("profiles")
        require(rows.length() <= MAX_PROFILES)
        val profiles = List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            val lengths = row.getJSONArray("purchaseLengthsNm")
            require(lengths.length() <= 200)
            MaterialProfile(
                row.get("id") as String,
                row.get("name") as String,
                row.get("material") as String,
                integer(row.get("kerfNm")),
                integer(row.get("startTrimNm")),
                integer(row.get("endTrimNm")),
                integer(row.get("thresholdNm")),
                List(lengths.length()) { integer(lengths.get(it)) }
            )
        }
        require(validLibrary(profiles))
        return profiles
    }
    private fun integer(value: Any): Long = when (value) {
        is Int -> value.toLong()
        is Long -> value
        else -> error("Invalid profile dimension")
    }
    private fun validLibrary(profiles: List<MaterialProfile>): Boolean =
        profiles.size <= MAX_PROFILES && profiles.all { it.valid() } &&
            profiles.map { it.id }.distinct().size == profiles.size &&
            profiles.indices.all { i -> profiles.take(i).none { it.name.equals(profiles[i].name, ignoreCase = true) } }
}
