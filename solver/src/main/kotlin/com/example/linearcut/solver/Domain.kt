package com.example.linearcut.solver

const val MM = 1_000_000L
const val INCH = 25_400_000L
const val MAX_LENGTH = 20_000L * MM
const val MAX_PRICE = 100_000_000L
enum class UnitKind { MM, INCH }
enum class Origin { EXISTING, PURCHASE }
enum class Mode { AVAILABLE, PURCHASE_ONLY }
enum class Objective { PURCHASE_LENGTH, PURCHASE_COST }
enum class Outcome {
    OPTIMAL,
    COMPLETE_BEST_FOUND,
    INFEASIBLE_PROVEN,
    SEARCH_INCOMPLETE,
    CANCELLED,
    INVALID_INPUT,
    INTERNAL_ERROR
}
enum class Tail { NONE, REUSABLE, SCRAP }

data class PartRow(val id: String, val label: String, val length: Long, val quantity: Int)
data class StockRow(
    val id: String,
    val label: String,
    val length: Long,
    val origin: Origin,
    val quantity: Int?,
    val price: Long? = null
)
data class Group(
    val id: String,
    val label: String,
    val kerf: Long,
    val startTrim: Long,
    val endTrim: Long,
    val threshold: Long,
    val parts: List<PartRow>,
    val stock: List<StockRow>
)
data class Project(
    val id: String,
    val name: String,
    val unit: UnitKind,
    val currency: String?,
    val revision: Long,
    val groups: List<Group>
)
data class PieceId(val rowId: String, val ordinal: Int)
data class Bar(
    val stockId: String,
    val ordinal: Int,
    val pieces: List<PieceId>,
    val trim: Long,
    val kerf: Long,
    val remainder: Long,
    val tail: Tail
)
data class GroupPlan(val groupId: String, val bars: List<Bar>, val unassigned: List<PieceId>)
data class Totals(
    val purchased: Long,
    val cost: Long?,
    val gross: Long,
    val count: Int,
    val finished: Long,
    val trim: Long,
    val kerf: Long,
    val reusable: Long,
    val scrap: Long
) {
    val waste get() = trim + kerf + scrap
}
data class Plan(
    val projectId: String,
    val revision: Long,
    val mode: Mode,
    val objective: Objective,
    val groups: List<GroupPlan>,
    val outcome: Outcome,
    val totals: Totals,
    val algorithmVersion: Int = 1
)
data class Result(val outcome: Outcome, val plan: Plan? = null, val error: String? = null)
data class Piece(val id: PieceId, val length: Long, val row: Int)

fun Group.instances(): List<Piece> = parts.flatMapIndexed { row, p ->
    (1..p.quantity).map { Piece(PieceId(p.id, it), p.length, row) }
}
fun Group.allowed(mode: Mode): List<StockRow> = stock.filter { mode == Mode.AVAILABLE || it.origin == Origin.PURCHASE }

object InputValidator {
    private const val MAX_QUANTITY_PER_ROW = 500
    private const val MAX_PROJECT_PIECES = 500L

    private fun String.validLabel(limit: Int) = codePointCount(0, length) <= limit
    private fun ids(values: List<String>) =
        values.all { it.isNotBlank() && it.validLabel(100) } && values.toSet().size == values.size
    fun structuralError(p: Project): String? {
        if (!p.id.validLabel(100) || p.id.isBlank() || p.name.isBlank() || !p.name.validLabel(120) ||
            p.revision !in 0 until Long.MAX_VALUE
        ) {
            return "Invalid project identity/name/revision"
        }
        if (p.currency != null &&
            runCatching {
                java.util.Currency.getInstance(p.currency)
            }.getOrNull()?.defaultFractionDigits?.let { it >= 0 } !=
            true
        ) {
            return "Invalid currency"
        }
        if (p.groups.size !in 1..20 || !ids(p.groups.map { it.id })) return "Invalid group count or IDs"
        if (p.groups.sumOf { it.parts.sumOf { row -> row.quantity.toLong() } } !in 0L..MAX_PROJECT_PIECES ||
            p.groups.sumOf { it.stock.size.toLong() } > 200L
        ) {
            return "Project exceeds piece or stock-row limit"
        }
        if (!ids(
                p.groups.flatMap { g ->
                    listOf(g.id) + g.parts.map { it.id } + g.stock.map { it.id }
                }
            )
        ) {
            return "Duplicate or invalid IDs"
        }
        for (g in p.groups) {
            if (!g.label.validLabel(100) || g.label.isBlank() ||
                listOf(g.kerf, g.startTrim, g.endTrim, g.threshold).any { it !in 0L..MAX_LENGTH }
            ) {
                return "Invalid group settings"
            }
            if (!ids(g.parts.map { it.id }) || !ids(g.stock.map { it.id })) return "Duplicate or invalid row IDs"
            if (g.parts.any {
                    !it.label.validLabel(100) || it.length !in 1L..MAX_LENGTH || it.quantity !in 1..MAX_QUANTITY_PER_ROW
                }
            ) {
                return "Invalid part"
            }
            for (s in g.stock) {
                if (!s.label.validLabel(100) || s.length !in 1L..MAX_LENGTH ||
                    (s.quantity != null && s.quantity !in 1..MAX_QUANTITY_PER_ROW) ||
                    (s.origin == Origin.EXISTING && (s.quantity == null || s.price != null)) ||
                    (s.price != null && (s.price !in 0L..MAX_PRICE || p.currency == null))
                ) {
                    return "Invalid stock"
                }
            }
        }
        return null
    }
    fun error(p: Project, mode: Mode, objective: Objective): String? {
        structuralError(p)?.let { return it }
        if (p.groups.all { it.parts.isEmpty() }) return "Add at least one part"
        if (objective == Objective.PURCHASE_COST &&
            p.groups.any { g -> g.allowed(mode).any { it.origin == Origin.PURCHASE && it.price == null } }
        ) {
            return "Unknown purchase price"
        }
        return null
    }
}

object Lengths {
    fun parse(raw: String, unit: UnitKind, decimalSeparator: Char = '.'): Long {
        val value = raw.trim().let {
            if (decimalSeparator == '.') {
                it
            } else {
                require('.' !in it || decimalSeparator !in it) { "Mixed decimal separators" }
                it.replace(decimalSeparator, '.')
            }
        }
        val fraction = Regex("(?:(\\d+)\\s+)?(\\d+)/(2|4|8|16|32|64)").matchEntire(value)
        val nm = if (fraction != null) {
            require(unit == UnitKind.INCH)
            val whole = fraction.groupValues[1].ifEmpty { "0" }.toLong()
            val numerator = fraction.groupValues[2].toLong()
            val denominator = fraction.groupValues[3].toLong()
            require(numerator < denominator)
            Math.addExact(Math.multiplyExact(whole, INCH), Math.multiplyExact(numerator, INCH / denominator))
        } else {
            val precision = if (unit == UnitKind.MM) 3 else 4
            require(Regex("\\d+(?:\\.\\d{1,$precision})?").matches(value)) { "Unsupported dimension" }
            value.toBigDecimal().multiply((if (unit == UnitKind.MM) MM else INCH).toBigDecimal()).longValueExact()
        }
        require(nm in 0L..MAX_LENGTH)
        return nm
    }

    fun exactMm(nm: Long): String = nm.toBigDecimal().divide(MM.toBigDecimal()).stripTrailingZeros().toPlainString()
    fun display(nm: Long, unit: UnitKind): String {
        val factor = if (unit == UnitKind.MM) MM else INCH
        val digits = if (unit == UnitKind.MM) 3 else 4
        val rounded = nm.toBigDecimal().divide(factor.toBigDecimal(), digits, java.math.RoundingMode.HALF_UP)
        val exact = rounded.multiply(factor.toBigDecimal()).compareTo(nm.toBigDecimal()) == 0
        return (if (exact) "" else "≈") + rounded.stripTrailingZeros().toPlainString()
    }
}

object Money {
    fun parse(raw: String, currency: String, decimalSeparator: Char = '.'): Long {
        val digits = java.util.Currency.getInstance(currency).defaultFractionDigits
        require(digits in 0..4)
        val value = raw.trim().let {
            if (decimalSeparator == '.') {
                it
            } else {
                require('.' !in it || decimalSeparator !in it)
                it.replace(decimalSeparator, '.')
            }
        }
        val pattern = if (digits == 0) "\\d+" else "\\d+(?:\\.\\d{1,$digits})?"
        require(Regex(pattern).matches(value))
        return value.toBigDecimal().movePointRight(digits).longValueExact().also { require(it in 0..MAX_PRICE) }
    }
    fun display(value: Long, currency: String): String = value.toBigDecimal().movePointLeft(
        java.util.Currency.getInstance(currency).defaultFractionDigits
    ).toPlainString()
}
