package com.example.linearcut.solver

/** All search is on an immutable input by contract. No Android dependencies. */
object Solver {
    data class Options(
        val nodeLimit: Int = 100_000,
        val timeoutMillis: Long = 5_000,
        val cancelled: () -> Boolean = { false }
    )
    private data class OpenBar(val row: Int, val ordinal: Int, val pieces: MutableList<Piece> = mutableListOf())
    private data class Candidate(
        val bars: List<Bar>,
        val missing: List<PieceId>,
        val totals: Totals,
        val key: List<Int>
    )
    private data class Searched(val candidate: Candidate, val exhausted: Boolean)
    private class Cancelled : RuntimeException()
    private class Budget(val options: Options) {
        private val start = System.nanoTime()
        fun expired(): Boolean {
            if (options.cancelled()) throw Cancelled()
            return System.nanoTime() - start >= options.timeoutMillis.coerceIn(0, 5_000) * 1_000_000L
        }
    }

    fun solve(p: Project, mode: Mode, objective: Objective, options: Options = Options()): Result {
        InputValidator.error(p, mode, objective)?.let { return Result(Outcome.INVALID_INPUT, error = it) }
        return try {
            val budget = Budget(options)
            val searched = p.groups.map { search(it, mode, objective, options, budget) }
            if (options.cancelled()) return Result(Outcome.CANCELLED)
            val complete = searched.all { it.candidate.missing.isEmpty() }
            val outcome = when {
                complete && searched.all { it.exhausted } -> Outcome.OPTIMAL
                complete -> Outcome.COMPLETE_BEST_FOUND
                searched.any { it.exhausted && it.candidate.missing.isNotEmpty() } -> Outcome.INFEASIBLE_PROVEN
                else -> Outcome.SEARCH_INCOMPLETE
            }
            val groups = p.groups.zip(searched).map { (g, s) -> GroupPlan(g.id, s.candidate.bars, s.candidate.missing) }
            val totals = searched.map { it.candidate.totals }.fold(emptyTotals(), ::add)
            val plan = Plan(p.id, p.revision, mode, objective, groups, outcome, totals)
            PlanValidator.validate(p, plan)?.let { return Result(Outcome.INTERNAL_ERROR, error = it) }
            Result(outcome, plan)
        } catch (_: Cancelled) {
            Result(Outcome.CANCELLED)
        }
    }

    private fun emptyTotals() = Totals(0, 0, 0, 0, 0, 0, 0, 0, 0)
    private fun add(a: Totals, b: Totals) = Totals(
        a.purchased + b.purchased, if (a.cost != null && b.cost != null) a.cost + b.cost else null,
        a.gross + b.gross, a.count + b.count, a.finished + b.finished,
        a.trim + b.trim, a.kerf + b.kerf, a.reusable + b.reusable, a.scrap + b.scrap
    )

    private fun remainder(g: Group, stock: StockRow, pieces: List<Piece>): Long {
        if (pieces.size == 1 && stock.length == pieces[0].length && g.startTrim == 0L && g.endTrim == 0L) return 0L
        return stock.length - g.startTrim - g.endTrim - pieces.sumOf { it.length + g.kerf }
    }

    private fun snapshot(g: Group, stock: List<StockRow>, bars: List<OpenBar>, missing: List<PieceId>): Candidate {
        val sorted = bars.sortedWith(compareBy<OpenBar> { it.row }.thenBy { it.ordinal })
        val key = mutableListOf<Int>()
        var totals = emptyTotals()
        val allocations = sorted.map { b ->
            val s = stock[b.row]
            val trim = g.startTrim + g.endTrim
            val length = b.pieces.sumOf { it.length }
            val left = remainder(g, s, b.pieces)
            val kerf = s.length - trim - length - left
            val tail = when {
                left == 0L -> Tail.NONE
                left >= g.threshold -> Tail.REUSABLE
                else -> Tail.SCRAP
            }
            val purchase = s.origin == Origin.PURCHASE
            totals = add(
                totals,
                Totals(
                    if (purchase) s.length else 0L, if (purchase) s.price else 0L,
                    s.length, 1, length, trim, kerf,
                    if (tail ==
                        Tail.REUSABLE
                    ) {
                        left
                    } else {
                        0L
                    },
                    if (tail == Tail.SCRAP) left else 0L
                )
            )
            key.add(b.row)
            key.add(b.ordinal)
            b.pieces.forEach {
                key.add(it.row)
                key.add(it.id.ordinal)
            }
            key.add(-1)
            Bar(s.id, b.ordinal, b.pieces.map { it.id }, trim, kerf, left, tail)
        }
        return Candidate(allocations, missing.toList(), totals, key)
    }

    private fun compare(a: Candidate, b: Candidate, objective: Objective): Int {
        val coverage = a.missing.size.compareTo(b.missing.size)
        if (coverage != 0) return coverage
        val x = a.totals
        val y = b.totals
        val numericA = buildList {
            if (objective == Objective.PURCHASE_COST) add(requireNotNull(x.cost))
            add(x.purchased)
            add(x.gross)
            add(x.count.toLong())
            add(x.waste)
        }
        val numericB = buildList {
            if (objective == Objective.PURCHASE_COST) add(requireNotNull(y.cost))
            add(y.purchased)
            add(y.gross)
            add(y.count.toLong())
            add(y.waste)
        }
        for (i in numericA.indices) if (numericA[i] != numericB[i]) return numericA[i].compareTo(numericB[i])
        for (i in 0 until minOf(a.key.size, b.key.size)) if (a.key[i] != b.key[i]) return a.key[i].compareTo(b.key[i])
        return a.key.size.compareTo(b.key.size)
    }

    private fun search(g: Group, mode: Mode, objective: Objective, options: Options, budget: Budget): Searched {
        val stock = g.allowed(mode)
        val pieces = g.instances().sortedWith(
            compareByDescending<Piece> {
                it.length
            }.thenBy { it.row }.thenBy { it.id.ordinal }
        )
        val caps = stock.map { it.quantity ?: pieces.size }
        var best = snapshot(g, stock, emptyList(), pieces.map { it.id })
        if (pieces.isEmpty()) return Searched(best, true)
        fun keep(candidate: Candidate) {
            if (compare(candidate, best, objective) < 0) best = candidate
        }
        fun stockChoices(piece: Piece, used: IntArray, preference: Boolean) =
            stock.indices.filter { used[it] < caps[it] && remainder(g, stock[it], listOf(piece)) >= 0 }
                .sortedWith(
                    compareBy<Int> {
                        if (preference && stock[it].origin == Origin.EXISTING) {
                            0L
                        } else if (preference && objective == Objective.PURCHASE_COST) {
                            requireNotNull(stock[it].price)
                        } else {
                            stock[it].length
                        }
                    }.thenBy { stock[it].length }.thenBy { it }
                )
        // First/best fit, with both shortest and objective-preferred new stock.
        for (bestFit in listOf(false, true)) {
            for (preference in listOf(false, true)) {
                if (budget.expired()) return Searched(best, false)
                val bars = mutableListOf<OpenBar>()
                val used = IntArray(stock.size)
                val missing = mutableListOf<PieceId>()
                for ((index, piece) in pieces.withIndex()) {
                    if (budget.expired()) {
                        missing.addAll(pieces.drop(index).map { it.id })
                        break
                    }
                    val eligible = bars.filter { remainder(g, stock[it.row], it.pieces + piece) >= 0 }
                    val existing = if (bestFit) {
                        eligible.minByOrNull {
                            remainder(g, stock[it.row], it.pieces + piece)
                        }
                    } else {
                        eligible.firstOrNull()
                    }
                    if (existing != null) {
                        existing.pieces.add(piece)
                    } else {
                        val row = stockChoices(piece, used, preference).firstOrNull()
                        if (row == null) {
                            missing.add(piece.id)
                        } else {
                            bars.add(OpenBar(row, ++used[row], mutableListOf(piece)))
                        }
                    }
                }
                keep(snapshot(g, stock, bars, missing))
            }
        }
        // Individual fit is a sound infeasibility certificate, even for large groups.
        if (pieces.any { piece -> stock.none { remainder(g, it, listOf(piece)) >= 0 } }) return Searched(best, true)
        if (pieces.size > 10 || budget.expired()) return Searched(best, false)

        // Complete allocations only: enumerate placement into every open bar and every
        // eligible new stock row. Assign successive ordinals to interchangeable instances.
        // A partial greedy result is retained if no full solution is found.
        val bars = mutableListOf<OpenBar>()
        val used = IntArray(stock.size)
        var nodes = 0
        var capped = false
        fun visit(index: Int) {
            if (capped) return
            if (budget.expired() || nodes >= options.nodeLimit.coerceIn(0, 100_000)) {
                capped = true
                return
            }
            nodes++
            if (index == pieces.size) {
                keep(snapshot(g, stock, bars, emptyList()))
                return
            }
            val piece = pieces[index]
            for (b in bars.toList()) {
                if (remainder(g, stock[b.row], b.pieces + piece) < 0) continue
                b.pieces.add(piece)
                visit(index + 1)
                b.pieces.removeAt(b.pieces.lastIndex)
                if (capped) return
            }
            for (row in stockChoices(piece, used, true)) {
                bars.add(OpenBar(row, ++used[row], mutableListOf(piece)))
                visit(index + 1)
                bars.removeAt(bars.lastIndex)
                used[row]--
                if (capped) return
            }
        }
        visit(0)
        return Searched(best, !capped)
    }
}
