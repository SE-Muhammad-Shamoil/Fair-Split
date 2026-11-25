package com.shamoil.hamarakhata.domain

import com.shamoil.hamarakhata.data.Advance
import com.shamoil.hamarakhata.data.Away
import com.shamoil.hamarakhata.data.Excuse
import com.shamoil.hamarakhata.data.ExcuseStatus
import com.shamoil.hamarakhata.data.Expense
import com.shamoil.hamarakhata.data.Member
import com.shamoil.hamarakhata.data.RequestStatus
import com.shamoil.hamarakhata.data.Settlement
import com.shamoil.hamarakhata.data.SettlementStatus
import com.shamoil.hamarakhata.data.Slot
import com.shamoil.hamarakhata.data.WaterRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitsTest {
    @Test fun equalSplitAddsUpAndSpreadsLeftoverPaisa() {
        val r = Splits.equal(1000, listOf("a", "b", "c")) as SplitResult.Ok
        assertEquals(1000L, r.shares.values.sum())
        assertEquals(mapOf("a" to 334L, "b" to 333L, "c" to 333L), r.shares)
    }

    @Test fun exactMustMatchTotal() {
        assertTrue(Splits.exact(1000, mapOf("a" to 500, "b" to 400)) is SplitResult.Error)
        assertEquals(SplitResult.Ok(mapOf("a" to 600L, "b" to 400L)), Splits.exact(1000, mapOf("a" to 600, "b" to 400)))
    }

    @Test fun percentMustBe100() {
        assertTrue(Splits.percent(1000, mapOf("a" to 50.0, "b" to 40.0)) is SplitResult.Error)
        val r = Splits.percent(999, mapOf("a" to 50.0, "b" to 50.0)) as SplitResult.Ok
        assertEquals(999L, r.shares.values.sum())
    }

    @Test fun sharesWeighted() {
        val r = Splits.shares(4000, mapOf("a" to 2, "b" to 1, "c" to 1)) as SplitResult.Ok
        assertEquals(mapOf("a" to 2000L, "b" to 1000L, "c" to 1000L), r.shares)
    }

    @Test fun itemsSumPerPerson() {
        val r = Splits.items(
            listOf(ItemLine("rice", 1000, listOf("a", "b")), ItemLine("milk", 300, listOf("a")))
        ) as SplitResult.Ok
        assertEquals(mapOf("a" to 800L, "b" to 500L), r.shares)
    }

    @Test fun moneyFormatAndParse() {
        assertEquals("Rs 1,234", Money.format(123400))
        assertEquals("Rs 12.50", Money.format(1250))
        assertEquals("− Rs 5", Money.format(-500))
        assertEquals(123450L, Money.parse("1,234.5"))
        assertEquals(null, Money.parse("abc"))
    }
}

class BalancesTest {
    private fun exp(payers: Map<String, Long>, shares: Map<String, Long>) =
        Expense("x", "t", payers.values.sum(), "Other", 0, "", payers, shares, "EQUAL", emptyList(), "a", 0)

    @Test fun netAndSimplify() {
        val e = listOf(
            exp(mapOf("a" to 3000), mapOf("a" to 1000, "b" to 1000, "c" to 1000)),
            exp(mapOf("b" to 600), mapOf("a" to 300, "c" to 300)),
        )
        val net = Balances.net(e, emptyList())
        assertEquals(mapOf("a" to 1700L, "b" to -400L, "c" to -1300L), net)
        val t = Balances.simplify(net)
        assertEquals(2, t.size)
        assertEquals(0L, t.sumOf { it.amount } - 1700L)
    }

    @Test fun onlyConfirmedSettlementsCount() {
        val e = listOf(exp(mapOf("a" to 1000), mapOf("b" to 1000)))
        val s = listOf(
            Settlement("1", "b", "a", 400, "cash", SettlementStatus.CONFIRMED, "", emptyList(), 0),
            Settlement("2", "b", "a", 600, "cash", SettlementStatus.PENDING, "", emptyList(), 0),
        )
        assertEquals(mapOf("a" to 600L, "b" to -600L), Balances.net(e, s))
    }
}

class DutyTest {
    private val members = listOf("a", "b", "c", "d", "e").map { Member(it, it, "", 0, "MEMBER", 0) }

    private fun done(at: Long, credits: List<String>, slots: List<String> = credits) = WaterRequest(
        "r$at", "a", at, RequestStatus.DONE, slots.map { Slot(it) }, emptyList(), credits, credits, at, "a", "", emptyList()
    )

    @Test fun backlogIsFairShareMinusDone() {
        val reqs = listOf(done(10, listOf("a", "b")), done(20, listOf("c", "d")))
        val s = Duty.stats(members, reqs, emptyList())
        assertEquals(0.8 - 1, s.backlog["a"]!!, 1e-9)
        assertEquals(0.8, s.backlog["e"]!!, 1e-9)
        assertEquals(0.0, s.backlog.values.sum(), 1e-9)
    }

    @Test fun excusedPersonDoesNotBuildBacklog() {
        val excuse = Excuse("x", "e", 0, 100, "home", ExcuseStatus.APPROVED, emptyList(), emptyList(), emptyList(), 0)
        val s = Duty.stats(members, listOf(done(10, listOf("a", "b"))), listOf(excuse))
        assertEquals(0.0, s.backlog["e"]!!, 1e-9)
        assertEquals(0.5, s.backlog["c"]!!, 1e-9)
    }

    @Test fun awayStillBuildsBacklogButSkipsNextUp() {
        val away = listOf(Away("1", "e", 0, 1000))
        val s = Duty.stats(members, listOf(done(10, listOf("a", "b"))), emptyList())
        assertEquals(0.4, s.backlog["e"]!!, 1e-9)
        val next = Duty.nextUp(members, s, now = 50, away = away, excuses = emptyList())
        assertEquals(listOf("c", "d"), next)
    }

    @Test fun nextUpSkipsDeclined() {
        val s = Duty.stats(members, emptyList(), emptyList())
        assertEquals(listOf("c", "d"), Duty.nextUp(members, s, 0, emptyList(), emptyList(), exclude = setOf("a", "b")))
    }

    @Test fun soloCountsAsConfiguredSlots() {
        assertEquals(listOf("a"), Duty.complete(listOf(Slot("a"), Slot("b")), listOf("a"), 1).credits)
        assertEquals(listOf("a", "a"), Duty.complete(listOf(Slot("a"), Slot("b")), listOf("a"), 2).credits)
    }

    @Test fun paidCoverCreditsBuyerAndPaysCoverer() {
        val slots = listOf(Slot("a"), Slot("b", advanceId = "adv1", coverBy = "c"))
        val c = Duty.complete(slots, listOf("a", "c"), 1)
        assertEquals(listOf("a", "b"), c.credits)
        assertEquals(listOf(CoverPayment("adv1", "b", "c")), c.payments)
    }

    @Test fun slotsUseOldestAdvanceInBuyoutGroups() {
        val adv = listOf(
            Advance("new", "g1", "b", "a", 1000, 5, 0, 20),
            Advance("old", "g1", "b", "a", 400, 2, 0, 10),
            Advance("other", "g2", "a", "a", 400, 2, 0, 5),
        )
        val slots = Duty.slotsFor(listOf("a", "b"), adv, setOf("g1"))
        assertEquals(null, slots[0].advanceId)
        assertEquals("old", slots[1].advanceId)
    }
}
