package com.example.linearcut.solver

/** Independent verification: does not call the optimizer or use its score arithmetic. */
object PlanValidator {
    fun validate(p: Project, plan: Plan): String? {
        InputValidator.error(p, plan.mode, plan.objective)?.let { return it }
        if (plan.projectId != p.id || plan.revision != p.revision ||
            plan.algorithmVersion != 1
        ) {
            return "Snapshot mismatch"
        }
        if (plan.groups.map { it.groupId } != p.groups.map { it.id }) return "Group mismatch"
        if (plan.outcome !in
            setOf(Outcome.OPTIMAL, Outcome.COMPLETE_BEST_FOUND, Outcome.INFEASIBLE_PROVEN, Outcome.SEARCH_INCOMPLETE)
        ) {
            return "Invalid plan status"
        }
        var purchase = 0L
        var cost: Long? = 0L
        var gross = 0L
        var count = 0
        var finished = 0L
        var trim = 0L
        var kerf = 0L
        var reusable = 0L
        var scrap = 0L
        val complete = plan.outcome == Outcome.OPTIMAL || plan.outcome == Outcome.COMPLETE_BEST_FOUND
        var missed = false
        for ((g, gp) in p.groups.zip(plan.groups)) {
            val demand = mutableMapOf<PieceId, Long>()
            for (row in g.parts) for (i in 1..row.quantity) demand[PieceId(row.id, i)] = row.length
            val supply = g.stock.associateBy { it.id }
            val used = mutableSetOf<Pair<String, Int>>()
            for (b in gp.bars) {
                val s = supply[b.stockId] ?: return "Unknown stock"
                if (plan.mode == Mode.PURCHASE_ONLY &&
                    s.origin == Origin.EXISTING
                ) {
                    return "Existing stock in purchase-only plan"
                }
                if (b.ordinal !in 1..(s.quantity ?: 500) || !used.add(s.id to b.ordinal) ||
                    b.pieces.isEmpty()
                ) {
                    return "Invalid stock instance"
                }
                var length = 0L
                for (id in b.pieces) length += demand.remove(id) ?: return "Unknown or duplicate part"
                val noCut = b.pieces.size == 1 && length == s.length && g.startTrim == 0L && g.endTrim == 0L
                val loss = if (noCut) 0L else g.kerf * b.pieces.size
                val trims = g.startTrim + g.endTrim
                val remaining = s.length - length - trims - loss
                val tail = if (remaining ==
                    0L
                ) {
                    Tail.NONE
                } else if (remaining >= g.threshold) {
                    Tail.REUSABLE
                } else {
                    Tail.SCRAP
                }
                if (remaining < 0 || b.trim != trims || b.kerf != loss || b.remainder != remaining ||
                    b.tail != tail
                ) {
                    return "Invalid physical allocation"
                }
                if (s.origin == Origin.PURCHASE) {
                    purchase += s.length
                    cost = if (cost == null || s.price == null) null else cost + s.price
                }
                gross += s.length
                count++
                finished += length
                trim += trims
                kerf += loss
                if (tail == Tail.REUSABLE) {
                    reusable += remaining
                } else if (tail == Tail.SCRAP) {
                    scrap += remaining
                }
            }
            if (gp.unassigned.toSet().size != gp.unassigned.size ||
                demand.keys != gp.unassigned.toSet()
            ) {
                return "Demand accounting mismatch"
            }
            if (demand.isNotEmpty()) missed = true
        }
        if (complete == missed) return "Coverage inconsistent with status"
        val expected = Totals(purchase, cost, gross, count, finished, trim, kerf, reusable, scrap)
        if (plan.totals != expected ||
            gross != finished + trim + kerf + reusable + scrap
        ) {
            return "Aggregate totals mismatch"
        }
        return null
    }
}
