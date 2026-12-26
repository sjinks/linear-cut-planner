package com.example.linearcut.solver

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SolverTest {
    private fun stock(
        length: Long,
        count: Int? = null,
        price: Long? = null,
        id: String = "s",
        origin: Origin = Origin.PURCHASE
    ) = StockRow(id, id, length * MM, origin, count, price)
    private fun p(
        lengths: List<Long>,
        stock: List<StockRow>,
        kerf: Long = 0,
        trim: Pair<Long, Long> = 0L to 0L,
        threshold: Long = 0
    ) = Project(
        "p",
        "Test",
        UnitKind.MM,
        "USD",
        1,
        listOf(
            Group(
                "g",
                "Material",
                kerf * MM,
                trim.first * MM,
                trim.second * MM,
                threshold * MM,
                lengths.mapIndexed { i, l ->
                    PartRow("p$i", "Part $i", l * MM, 1)
                },
                stock
            )
        )
    )
    private fun solve(
        p: Project,
        objective: Objective = Objective.PURCHASE_LENGTH,
        mode: Mode = Mode.AVAILABLE,
        options: Solver.Options = Solver.Options()
    ) = Solver.solve(p, mode, objective, options).also { assertNotEquals(Outcome.INTERNAL_ERROR, it.outcome, it.error) }

    @Test fun physicalExamples() {
        val a = solve(p(listOf(2400, 1800, 1500), listOf(stock(6000, 1)), 3)).plan!!
        assertEquals(Outcome.OPTIMAL, a.outcome)
        assertEquals(291 * MM, a.totals.reusable)
        assertEquals(9 * MM, a.totals.kerf)
        assertEquals(5700 * MM, a.totals.finished)
        assertEquals(Outcome.INFEASIBLE_PROVEN, solve(p(listOf(3000, 3000), listOf(stock(6000, 1)), 3)).outcome)
        val b = solve(p(listOf(3000, 3000), listOf(stock(6006, 1)), 3)).plan!!
        assertEquals(0L, b.totals.reusable)
        assertEquals(6 * MM, b.totals.kerf)
        val c = solve(p(listOf(6000), listOf(stock(6000, 1)), 3)).plan!!
        assertEquals(0L, c.totals.kerf)
        assertEquals(Outcome.INFEASIBLE_PROVEN, solve(p(listOf(6000), listOf(stock(6000, 1)), 3, 1L to 0L)).outcome)
        for (threshold in listOf(1969L, 1970L)) {
            val t = solve(p(listOf(2000, 2000), listOf(stock(6000, 1)), 3, 10L to 15L, threshold)).plan!!.totals
            assertEquals(25 * MM, t.trim)
            assertEquals(6 * MM, t.kerf)
            assertEquals(1969 * MM, if (threshold == 1969L) t.reusable else t.scrap)
        }
    }

    @Test fun objectives() {
        val sample =
            p(listOf(3000, 2900), listOf(stock(4000, price = 200, id = "a"), stock(6000, price = 900, id = "b")))
        assertEquals(6000 * MM, solve(sample).plan!!.totals.purchased)
        assertEquals(400L, solve(sample, Objective.PURCHASE_COST).plan!!.totals.cost)
        val existing = stock(3000, 1, id = "e", origin = Origin.EXISTING)
        val singleExisting = p(listOf(2500, 2500), listOf(existing, stock(6000, price = 900)))
        assertEquals(6000 * MM, solve(singleExisting).plan!!.totals.gross)
        val twoExisting = singleExisting.copy(
            groups = singleExisting.groups.map {
                it.copy(stock = listOf(existing.copy(quantity = 2), stock(6000, price = 900)))
            }
        )
        assertEquals(0L, solve(twoExisting).plan!!.totals.purchased)
        assertEquals(6000 * MM, solve(twoExisting, mode = Mode.PURCHASE_ONLY).plan!!.totals.purchased)
        assertEquals(Outcome.INVALID_INPUT, solve(p(listOf(1), listOf(stock(2))), Objective.PURCHASE_COST).outcome)
    }

    @Test fun equalLengthRowsWithDifferentPricesAndCaps() {
        val input = p(listOf(7, 7, 7, 4), listOf(stock(7, 1, 8, "a"), stock(7, 1, 4, "b"), stock(11, 2, 7, "c")))
        val length = solve(input).plan!!.totals
        val cost = solve(input, Objective.PURCHASE_COST).plan!!.totals
        assertEquals(25 * MM, length.purchased)
        assertEquals(19L, length.cost)
        assertEquals(29 * MM, cost.purchased)
        assertEquals(18L, cost.cost)
    }

    @Test fun largeInputBenchmarkSmoke() {
        for (n in listOf(100, 500)) {
            val input =
                p(
                    List(n) {
                        (1000 + it % 11).toLong()
                    },
                    listOf(stock(6000, id = "a"), stock(4000, id = "b"), stock(8000, id = "c"))
                )
            val start = System.nanoTime()
            val result = solve(input)
            println("$n pieces: " + ((System.nanoTime() - start) / 1_000_000) + " ms")
            assertEquals(Outcome.COMPLETE_BEST_FOUND, result.outcome)
            assertNull(PlanValidator.validate(input, result.plan!!))
        }
    }

    @Test fun exactCounterexampleAndBounds() {
        val input = p(listOf(6, 5, 3, 2, 2, 2), listOf(stock(10)))
        val exact = solve(input).plan!!
        assertEquals(Outcome.OPTIMAL, exact.outcome)
        assertEquals(2, exact.totals.count)
        val bounded = solve(input, options = Solver.Options(nodeLimit = 0)).plan!!
        assertEquals(Outcome.COMPLETE_BEST_FOUND, bounded.outcome)
        assertEquals(3, bounded.totals.count)
        assertEquals(Outcome.CANCELLED, solve(input, options = Solver.Options(cancelled = { true })).outcome)
        assertEquals(Outcome.SEARCH_INCOMPLETE, solve(input, options = Solver.Options(timeoutMillis = 0)).outcome)
    }

    @Test fun validationRejectsMutations() {
        val input = p(listOf(3, 3), listOf(stock(10, 1)), 1)
        val plan = solve(input).plan!!
        val group = plan.groups.single()
        val bar = group.bars.single()
        assertNull(PlanValidator.validate(input, plan))
        for (bad in listOf(
            bar.copy(pieces = listOf(bar.pieces[0], bar.pieces[0])),
            bar.copy(remainder = 0),
            bar.copy(ordinal = 2),
            bar.copy(tail = Tail.NONE),
            bar.copy(stockId = "unknown")
        )) {
            assertNotNull(PlanValidator.validate(input, plan.copy(groups = listOf(group.copy(bars = listOf(bad))))))
        }
        assertNotNull(PlanValidator.validate(input, plan.copy(revision = 0)))
        assertNotNull(PlanValidator.validate(input, plan.copy(totals = plan.totals.copy(gross = 0))))
        assertNotNull(
            PlanValidator.validate(
                input,
                plan.copy(
                    mode = Mode.PURCHASE_ONLY,
                    groups = listOf(group.copy(bars = listOf(bar.copy(stockId = "unknown"))))
                )
            )
        )
    }

    @Test fun dimensions() {
        assertEquals(INCH, Lengths.parse("1", UnitKind.INCH))
        assertEquals(396875L, Lengths.parse("1/64", UnitKind.INCH))
        assertEquals(1500000L, Lengths.parse("1,5", UnitKind.MM, ','))
        assertEquals("≈0.397", Lengths.display(396875, UnitKind.MM))
        for (bad in listOf("-1", "1.0001", "NaN", "99999999999999999999", "1/0")) {
            assertFails {
                Lengths.parse(bad, UnitKind.MM)
            }
        }
    }

    @Test fun moneyUsesCurrencyPrecision() {
        assertEquals(1234L, Money.parse("12.34", "USD"))
        assertEquals(1234L, Money.parse("12,34", "USD", ','))
        assertEquals(1234L, Money.parse("1234", "JPY"))
        assertEquals(1234L, Money.parse("1.234", "KWD"))
        assertFails { Money.parse("12.345", "USD") }
        assertFails { Money.parse("1.5", "JPY") }
        assertFails { Money.parse("-1", "USD") }
        assertEquals("12.34", Money.display(1234, "USD"))
    }

    @Test fun independentOracle() {
        val rng = Random(4362)
        repeat(100) {
            val input = p(
                List(rng.nextInt(1, 6)) { rng.nextLong(1, 9) },
                listOf(
                    stock(rng.nextLong(4, 11), rng.nextInt(1, 3), rng.nextLong(1, 8), "a"),
                    stock(rng.nextLong(4, 12), null, rng.nextLong(1, 8), "b"),
                    stock(rng.nextLong(4, 10), 1, id = "c", origin = Origin.EXISTING)
                ),
                rng.nextLong(0, 2),
                threshold = rng.nextLong(0, 4)
            )
            for (objective in Objective.entries) {
                val result = solve(input, objective)
                val expected = oracle(input.groups.single(), objective)
                if (expected == null) {
                    assertEquals(Outcome.INFEASIBLE_PROVEN, result.outcome)
                } else {
                    assertEquals(Outcome.OPTIMAL, result.outcome)
                    assertEquals(expected, score(result.plan!!.totals, objective))
                }
            }
        }
    }
    private fun score(t: Totals, o: Objective) = (if (o == Objective.PURCHASE_COST) listOf(t.cost!!) else emptyList()) +
        listOf(t.purchased, t.gross, t.count.toLong(), t.waste)

    // Independent search assigns each demanded length to a concrete numbered stock slot.
    // Unlike the production search it pre-expands supply, then checks all complete assignments.
    private fun oracle(g: Group, o: Objective): List<Long>? {
        val demand = g.parts.flatMap { List(it.quantity) { _ -> it.length } }
        val supply = g.stock.flatMap { s -> List(minOf(s.quantity ?: demand.size, demand.size)) { s } }
        val assigned = IntArray(demand.size)
        var best: List<Long>? = null
        fun better(a: List<Long>, b: List<Long>): Boolean =
            a.indices.firstOrNull { a[it] != b[it] }?.let { a[it] < b[it] } ?: false
        fun visit(i: Int) {
            if (i < demand.size) {
                for (s in supply.indices) {
                    assigned[i] = s
                    visit(i + 1)
                }
                return
            }
            var gross = 0L
            var purchased = 0L
            var cost = 0L
            var bars = 0L
            var waste = 0L
            for (s in supply.indices) {
                val cuts = demand.indices.filter { assigned[it] == s }.map { demand[it] }
                if (cuts.isEmpty()) continue
                val stock = supply[s]
                val trim = g.startTrim + g.endTrim
                val saw = if (cuts.size == 1 && cuts[0] == stock.length && trim == 0L) 0L else cuts.size * g.kerf
                val tail = stock.length - cuts.sum() - trim - saw
                if (tail < 0) return
                gross += stock.length
                bars++
                waste += trim + saw + (if (tail < g.threshold) tail else 0)
                if (stock.origin == Origin.PURCHASE) {
                    purchased += stock.length
                    cost += stock.price!!
                }
            }
            val candidate =
                (
                    if (o == Objective.PURCHASE_COST) {
                        listOf(
                            cost
                        )
                    } else {
                        emptyList()
                    }
                    ) + listOf(purchased, gross, bars, waste)
            if (best == null || better(candidate, best!!)) best = candidate
        }
        visit(0)
        return best
    }

    @Test fun repeatedLabelsAndGroups() {
        val input = p(listOf(4, 4), listOf(stock(10, 1)))
        val group = input.groups.single()
        // Same labels and lengths, distinct persistent part identities.
        val second = group.copy(
            id = "another",
            parts = group.parts.map {
                it.copy(id = "another-" + it.id)
            },
            stock = emptyList()
        )
        val both = input.copy(groups = listOf(group, second))
        val plan = solve(both).plan!!
        assertEquals(Outcome.INFEASIBLE_PROVEN, plan.outcome)
        assertEquals(2, plan.groups[1].unassigned.size)
        assertEquals(2, plan.groups[0].bars.single().pieces.toSet().size)
    }
}
