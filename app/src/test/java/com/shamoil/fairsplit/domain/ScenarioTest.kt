package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Advance
import com.shamoil.fairsplit.data.Away
import com.shamoil.fairsplit.data.DutyLog
import com.shamoil.fairsplit.data.DutyType
import com.shamoil.fairsplit.data.Excuse
import com.shamoil.fairsplit.data.ExcuseStatus
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.Member
import com.shamoil.fairsplit.data.Settlement
import com.shamoil.fairsplit.data.SettlementStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * Simulates different kinds of households end to end on the money and duty logic, and checks the
 * invariants that must always hold: nobody's money appears or disappears, settling up actually
 * settles, and duty rotations stay fair.
 */
class ScenarioTest {

    private fun expense(id: String, payers: Map<String, Long>, shares: Map<String, Long>, at: Long = 0) =
        Expense(id, id, payers.values.sum(), "Other", at, "", payers, shares, "EQUAL", emptyList(), payers.keys.first(), at)

    private fun settleAll(net: Map<String, Long>): List<Settlement> =
        Balances.simplify(net).mapIndexed { i, t -> Settlement("s$i", t.from, t.to, t.amount, "Cash", SettlementStatus.CONFIRMED, "", emptyList(), 0) }

    /** Five flatmates, a month of rent, bills and groceries with every split type. */
    @Test fun fivePersonFlatMonth() {
        val p = listOf("ali", "bilal", "hamza", "usman", "me")
        val e = mutableListOf<Expense>()
        e += expense("rent", mapOf("me" to 15_000_000), (Splits.equal(15_000_000, p) as SplitResult.Ok).shares)
        e += expense("bill", mapOf("ali" to 1_480_000), (Splits.shares(1_480_000, mapOf("ali" to 2, "bilal" to 1, "hamza" to 1, "usman" to 1, "me" to 1)) as SplitResult.Ok).shares)
        e += expense("grocery", mapOf("bilal" to 600_000, "hamza" to 400_000), (Splits.percent(1_000_000, mapOf("bilal" to 25.0, "hamza" to 25.0, "usman" to 25.0, "me" to 25.0)) as SplitResult.Ok).shares)
        e += expense("items", mapOf("usman" to 150_000), (Splits.items(listOf(ItemLine("rice", 100_000, listOf("ali", "me")), ItemLine("milk", 50_000, listOf("usman")))) as SplitResult.Ok).shares)
        e.forEach { assertEquals("expense ${it.id} balances", it.payers.values.sum(), it.shares.values.sum()) }

        val net = Balances.net(e, emptyList())
        assertEquals(0L, net.values.sum())
        // Settling up with the suggested transfers leaves everyone at zero.
        val after = Balances.net(e, settleAll(net))
        assertTrue(after.values.all { it == 0L })
        assertTrue(Balances.simplify(net).size <= p.size - 1)
    }

    /** A family of four where one parent pays almost everything; kids owe nothing. */
    @Test fun familyOnePayer() {
        val e = (1..30).map { d ->
            expense("d$d", mapOf("mom" to 2_000L * d), (Splits.equal(2_000L * d, listOf("mom", "dad")) as SplitResult.Ok).shares, d.toLong())
        }
        val net = Balances.net(e, emptyList())
        assertEquals(0L, net["kid"] ?: 0L)
        assertEquals(-(net["mom"] ?: 0L), net["dad"])
        assertEquals(listOf(Transfer("dad", "mom", net["mom"]!!)), Balances.simplify(net))
    }

    /** A couple splitting many tiny odd amounts: rounding must never leak a paisa. */
    @Test fun coupleManyTinyAmounts() {
        val r = Random(1)
        val e = (1..500).map { i ->
            val amt = 1L + r.nextInt(999)
            val payer = if (r.nextBoolean()) "a" else "b"
            expense("t$i", mapOf(payer to amt), (Splits.equal(amt, listOf("a", "b")) as SplitResult.Ok).shares)
        }
        val net = Balances.net(e, emptyList())
        assertEquals(0L, net.values.sum())
        val pw = Balances.pairwise(e, emptyList())
        assertTrue(pw.size <= 1)
    }

    /** Randomised households: invariants hold for any mix of payers, splits and payments. */
    @Test fun randomHouseholdsKeepMoneyConsistent() {
        val r = Random(42)
        repeat(200) { round ->
            val people = (0 until 2 + r.nextInt(7)).map { "p$it" }
            val e = (0 until 1 + r.nextInt(25)).map { i ->
                val total = 1L + r.nextInt(5_000_000)
                val payers = people.shuffled(r).take(1 + r.nextInt(2))
                val payerMap = Splits.byWeights(total, payers.associateWith { 1.0 + r.nextInt(3) })
                val sharers = people.shuffled(r).take(1 + r.nextInt(people.size))
                val shares = Splits.byWeights(total, sharers.associateWith { 1.0 + r.nextInt(4) })
                expense("r$round-$i", payerMap, shares)
            }
            val net = Balances.net(e, emptyList())
            assertEquals("round $round sums to zero", 0L, net.values.sum())
            val after = Balances.net(e, settleAll(net))
            assertTrue("round $round settles", after.values.all { it == 0L })
            // Pairwise debts add up to the same per-person totals.
            val fromPairs = mutableMapOf<String, Long>()
            Balances.pairwise(e, emptyList()).forEach {
                fromPairs[it.to] = (fromPairs[it.to] ?: 0) + it.amount
                fromPairs[it.from] = (fromPairs[it.from] ?: 0) - it.amount
            }
            net.forEach { (k, v) -> assertEquals("round $round person $k", v, fromPairs[k] ?: 0L) }
        }
    }

    /** Duty rotation over a long period stays fair for everyone who was there. */
    @Test fun dutyRotationStaysFair() {
        val members = listOf("a", "b", "c", "d", "e").map { Member(it, it, "", 0, "MEMBER", 0) }
        val type = DutyType("w", "Water", "water", 2, true, 0)
        val logs = mutableListOf<DutyLog>()
        repeat(100) { i ->
            val stats = Duty.stats(type, members, logs, emptyList())
            val last = logs.lastOrNull()?.doers?.toSet() ?: emptySet()
            val next = Duty.nextUp(members, stats, i.toLong(), emptyList(), emptyList(), 2, last)
            val c = Duty.complete(next.map { com.shamoil.fairsplit.data.Slot(it) }, next, 1)
            logs += DutyLog("l$i", type.id, next, next, c.credits, i.toLong(), "a", "", emptyList())
        }
        val s = Duty.stats(type, members, logs, emptyList())
        assertEquals(0.0, s.backlog.values.sum(), 1e-6)
        assertTrue("everyone within one turn of fair", s.backlog.values.all { kotlin.math.abs(it) <= 1.0 + 1e-9 })
        assertEquals(40, s.done["a"]) // 100 turns × 2 people ÷ 5
    }

    /** Away people are never picked; excused people are never picked and don't build backlog. */
    @Test fun dutyRespectsAwayAndExcuses() {
        val members = listOf("a", "b", "c", "d").map { Member(it, it, "", 0, "MEMBER", 0) }
        val type = DutyType("t", "Trash", "trash", 1, true, 0)
        val away = listOf(Away("1", "a", 0, 10_000))
        val excuse = listOf(Excuse("x", "b", 0, 10_000, "exams", ExcuseStatus.APPROVED, emptyList(), emptyList(), emptyList(), 0))
        val logs = mutableListOf<DutyLog>()
        repeat(40) { i ->
            val st = Duty.stats(type, members, logs, excuse)
            val next = Duty.nextUp(members, st, i.toLong(), away, excuse, 1)
            assertTrue(next.none { it == "a" || it == "b" })
            logs += DutyLog("l$i", type.id, next, next, next, i.toLong(), "c", "", emptyList())
        }
        val s = Duty.stats(type, members, logs, excuse)
        assertEquals(0.0, s.backlog["b"]!!, 1e-9)  // excused: no backlog
        assertTrue(s.backlog["a"]!! > 0)            // away: backlog grows
    }

    /** Buy-out: a buyer pays ahead, others cover; the buyer stays even on duty. */
    @Test fun buyoutKeepsBuyerEven() {
        val members = listOf("a", "b", "c").map { Member(it, it, "", 0, "MEMBER", 0) }
        val type = DutyType("t", "Trash", "trash", 1, true, 0)
        val adv = listOf(Advance("adv", "g", "a", "b", 30_000, 10, 0, 0))
        val logs = mutableListOf<DutyLog>()
        var paid = 0
        repeat(30) { i ->
            val st = Duty.stats(type, members, logs, emptyList())
            val next = Duty.nextUp(members, st, i.toLong(), emptyList(), emptyList(), 1)
            val slots = Duty.slotsFor(next, adv, setOf("g"))
            val doers = if (next == listOf("a")) listOf("c") else next
            val c = Duty.complete(slots, doers, 1)
            paid += c.payments.size
            logs += DutyLog("l$i", type.id, next, doers, c.credits, i.toLong(), "c", "", emptyList())
        }
        val s = Duty.stats(type, members, logs, emptyList())
        assertTrue(paid > 0)
        assertTrue(kotlin.math.abs(s.backlog["a"]!!) <= 1.0)
        assertEquals(paid, s.boughtOut["a"])
    }
}
