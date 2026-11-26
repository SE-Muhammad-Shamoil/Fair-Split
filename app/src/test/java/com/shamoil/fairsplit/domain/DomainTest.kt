package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Advance
import com.shamoil.fairsplit.data.Away
import com.shamoil.fairsplit.data.Excuse
import com.shamoil.fairsplit.data.ExcuseStatus
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.Member
import com.shamoil.fairsplit.data.Settlement
import com.shamoil.fairsplit.data.SettlementStatus
import com.shamoil.fairsplit.data.Slot
import com.shamoil.fairsplit.data.DutyLog
import com.shamoil.fairsplit.data.DutyType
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

    @Test fun everySettlementCountsAndCanSettleFully() {
        val e = listOf(exp(mapOf("a" to 1000), mapOf("b" to 1000)))
        val s = listOf(
            Settlement("1", "b", "a", 400, "cash", SettlementStatus.CONFIRMED, "", emptyList(), 0),
            Settlement("2", "b", "a", 600, "cash", SettlementStatus.PENDING, "", emptyList(), 0),
        )
        // Payments count as soon as anyone records them: 400 + 600 settles the 1000 debt.
        assertEquals(mapOf("a" to 0L, "b" to 0L), Balances.net(e, s))
    }
}

class DutyTest {
    private val members = listOf("a", "b", "c", "d", "e").map { Member(it, it, "", 0, "MEMBER", 0) }
    private val water = DutyType("w", "Water", "water", 2, true, 0)
    private val trash = DutyType("t", "Trash", "trash", 1, true, 0)

    private fun log(type: DutyType, at: Long, doers: List<String>, expected: List<String> = doers, credits: List<String> = doers) =
        DutyLog("l$at${type.id}", type.id, expected, doers, credits, at, "a", "", emptyList())

    @Test fun backlogIsFairShareMinusDone() {
        val logs = listOf(log(water, 10, listOf("a", "b")), log(water, 20, listOf("c", "d")))
        val s = Duty.stats(water, members, logs, emptyList())
        assertEquals(0.8 - 1, s.backlog["a"]!!, 1e-9)
        assertEquals(0.8, s.backlog["e"]!!, 1e-9)
        assertEquals(0.0, s.backlog.values.sum(), 1e-9)
    }

    @Test fun eachDutyHasItsOwnRotation() {
        val logs = listOf(log(water, 10, listOf("a", "b")), log(trash, 20, listOf("e")))
        val w = Duty.stats(water, members, logs, emptyList())
        val t = Duty.stats(trash, members, logs, emptyList())
        assertEquals(-0.6, w.backlog["a"]!!, 1e-9)
        assertEquals(0.4, w.backlog["e"]!!, 1e-9)
        assertEquals(-0.8, t.backlog["e"]!!, 1e-9)
        assertEquals(0.2, t.backlog["a"]!!, 1e-9)
    }

    @Test fun excusedPersonDoesNotBuildBacklog() {
        val excuse = Excuse("x", "e", 0, 100, "home", ExcuseStatus.APPROVED, emptyList(), emptyList(), emptyList(), 0)
        val s = Duty.stats(water, members, listOf(log(water, 10, listOf("a", "b"))), listOf(excuse))
        assertEquals(0.0, s.backlog["e"]!!, 1e-9)
        assertEquals(0.5, s.backlog["c"]!!, 1e-9)
    }

    @Test fun awayStillBuildsBacklogButSkipsNextUp() {
        val away = listOf(Away("1", "e", 0, 1000))
        val s = Duty.stats(water, members, listOf(log(water, 10, listOf("a", "b"))), emptyList())
        assertEquals(0.4, s.backlog["e"]!!, 1e-9)
        assertEquals(listOf("c", "d"), Duty.nextUp(members, s, 50, away, emptyList(), count = 2))
    }

    @Test fun nextUpTakesPerTurnPeople() {
        val s = Duty.stats(trash, members, emptyList(), emptyList())
        assertEquals(1, Duty.nextUp(members, s, 0, emptyList(), emptyList(), count = 1).size)
    }

    @Test fun someoneElseDoingItGetsTheCredit() {
        val c = Duty.complete(listOf(Slot("a"), Slot("b")), listOf("a", "c"), 1)
        assertEquals(listOf("a", "c"), c.credits)
        assertEquals(emptyList<CoverPayment>(), c.payments)
    }

    @Test fun soloCountsAsConfiguredTurns() {
        assertEquals(listOf("a"), Duty.complete(listOf(Slot("a"), Slot("b")), listOf("a"), 1).credits)
        assertEquals(listOf("a", "a"), Duty.complete(listOf(Slot("a"), Slot("b")), listOf("a"), 2).credits)
    }

    @Test fun coveringABuyerIsPaidAndBuyerGetsCredit() {
        val slots = listOf(Slot("a"), Slot("b", advanceId = "adv1"))
        val c = Duty.complete(slots, listOf("a", "c"), 1)
        assertEquals(listOf("a", "b"), c.credits)
        assertEquals(listOf(CoverPayment("adv1", "b", "c")), c.payments)
        val s = Duty.stats(water, members, listOf(log(water, 10, listOf("a", "c"), listOf("a", "b"), c.credits)), emptyList())
        assertEquals(1, s.boughtOut["b"])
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

class PairwiseAndValidationTest {
    private fun exp(payers: Map<String, Long>, shares: Map<String, Long>) =
        com.shamoil.fairsplit.data.Expense("x", "t", payers.values.sum(), "Other", 0, "", payers, shares, "EQUAL", emptyList(), "a", 0)

    @Test fun pairwiseMatchesNetTotals() {
        val e = listOf(
            exp(mapOf("a" to 3000), mapOf("a" to 1000, "b" to 1000, "c" to 1000)),
            exp(mapOf("b" to 600), mapOf("a" to 300, "c" to 300)),
            exp(mapOf("a" to 500, "c" to 500), mapOf("a" to 333, "b" to 333, "c" to 334)),
        )
        val net = Balances.net(e, emptyList())
        val pw = Balances.pairwise(e, emptyList())
        val fromPairs = mutableMapOf<String, Long>()
        pw.forEach { fromPairs[it.to] = (fromPairs[it.to] ?: 0) + it.amount; fromPairs[it.from] = (fromPairs[it.from] ?: 0) - it.amount }
        net.forEach { (k, v) -> assertEquals("person $k", v, fromPairs[k] ?: 0L) }
    }

    @Test fun pairwiseNetsOppositeDebts() {
        val e = listOf(exp(mapOf("a" to 1000), mapOf("b" to 1000)), exp(mapOf("b" to 400), mapOf("a" to 400)))
        assertEquals(listOf(Transfer("b", "a", 600)), Balances.pairwise(e, emptyList()))
    }

    @Test fun confirmedSettlementClearsPairwiseDebt() {
        val e = listOf(exp(mapOf("a" to 1000), mapOf("b" to 1000)))
        val s = listOf(com.shamoil.fairsplit.data.Settlement("1", "b", "a", 1000, "cash", com.shamoil.fairsplit.data.SettlementStatus.CONFIRMED, "", emptyList(), 0))
        assertEquals(emptyList<Transfer>(), Balances.pairwise(e, s))
    }

    @Test fun simplifyNeverNeedsMoreTransfersThanPeopleMinusOne() {
        val net = mapOf("a" to 500L, "b" to -200L, "c" to -100L, "d" to -200L)
        val t = Balances.simplify(net)
        assertTrue(t.size <= 3)
        assertEquals(500L, t.sumOf { it.amount })
    }

    @Test fun myImpactLentAndBorrowed() {
        val e = exp(mapOf("a" to 900), mapOf("a" to 300, "b" to 300, "c" to 300))
        assertEquals(600L, Balances.myImpact(e, "a"))
        assertEquals(-300L, Balances.myImpact(e, "b"))
        assertEquals(0L, Balances.myImpact(e, "z"))
    }

    @Test fun cleanStripsControlAndBidiCharacters() {
        assertEquals("Rent paid", Validate.clean("  Rent‮   paid\u0007 "))
        assertEquals("a\nb", Validate.clean("a\n\u0000b", keepNewlines = true))
    }

    @Test fun nameRules() {
        assertEquals("Enter a name", Validate.name("   "))
        assertTrue(Validate.name("x".repeat(41)) != null)
        assertTrue(Validate.name("<script>") != null)
        assertEquals(null, Validate.name("Ali Khan"))
    }

    @Test fun amountRules() {
        assertTrue(Validate.amount(0) != null)
        assertTrue(Validate.amount(-5) != null)
        assertTrue(Validate.amount(Limits.MAX_AMOUNT + 1) != null)
        assertEquals(null, Validate.amount(100))
    }

    @Test fun csvCellsCannotRunFormulas() {
        assertEquals("\"'=HYPERLINK(1)\"", Validate.csvCell("=HYPERLINK(1)"))
        assertEquals("\"say \"\"hi\"\"\"", Validate.csvCell("say \"hi\""))
        assertEquals("\"'+92\"", Validate.csvCell("+92"))
    }

    @Test fun inviteCodeFormat() {
        assertTrue(Validate.inviteCode("TPDVNA"))
        assertTrue(!Validate.inviteCode("TPDV0A"))
        assertTrue(!Validate.inviteCode("abc"))
    }
}
