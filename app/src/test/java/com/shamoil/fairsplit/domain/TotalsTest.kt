package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Account
import com.shamoil.fairsplit.data.EntryType
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.Settlement
import com.shamoil.fairsplit.data.SettlementStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

/**
 * Paging relies on running totals: every add, edit and delete bumps them by a delta instead of
 * recomputing from the full history. These tests replay random histories and check the running
 * totals always equal a full recompute.
 */
class TotalsTest {
    private val people = listOf("a", "b", "c", "d", "e")

    private fun add(into: MutableMap<String, Long>, d: Map<String, Long>) =
        d.forEach { (k, v) -> into[k] = (into[k] ?: 0L) + v }

    private fun clean(m: Map<String, Long>) = m.filterValues { it != 0L }

    private fun randomExpense(r: Random, id: String): Expense {
        val amount = 1L + r.nextInt(500_000)
        val sharers = people.shuffled(r).take(1 + r.nextInt(people.size))
        val payer = people[r.nextInt(people.size)]
        return Expense(
            id, "t", amount, "Other", r.nextLong(), "", mapOf(payer to amount),
            (Splits.equal(amount, sharers) as SplitResult.Ok).shares, "EQUAL", emptyList(), payer, 0,
        )
    }

    @Test
    fun runningNetMatchesFullRecompute() {
        val r = Random(7)
        repeat(50) {
            val expenses = mutableMapOf<String, Expense>()
            val settlements = mutableMapOf<String, Settlement>()
            val running = mutableMapOf<String, Long>()
            repeat(200) { step ->
                when (r.nextInt(6)) {
                    0, 1 -> { // add
                        val e = randomExpense(r, "e$step"); expenses[e.id] = e
                        add(running, Balances.impact(e))
                    }
                    2 -> expenses.keys.randomOrNull(r)?.let { id -> // edit
                        val old = expenses.getValue(id); val new = randomExpense(r, id); expenses[id] = new
                        add(running, Balances.delta(Balances.impact(new), Balances.impact(old)))
                    }
                    3 -> expenses.keys.randomOrNull(r)?.let { id -> // delete
                        add(running, Balances.delta(emptyMap(), Balances.impact(expenses.remove(id))))
                    }
                    4 -> { // payment, pending or confirmed straight away
                        val (from, to) = people.shuffled(r).take(2)
                        val s = Settlement("s$step", from, to, 1L + r.nextInt(100_000), "Cash",
                            if (r.nextBoolean()) SettlementStatus.CONFIRMED else SettlementStatus.PENDING, "", emptyList(), 0)
                        settlements[s.id] = s; add(running, Balances.impact(s))
                    }
                    5 -> settlements.keys.randomOrNull(r)?.let { id -> // anyone removes a payment
                        val s = settlements.remove(id)
                        add(running, Balances.delta(emptyMap(), Balances.impact(s)))
                    }
                }
                assertEquals(clean(Balances.net(expenses.values.toList(), settlements.values.toList())), clean(running))
            }
            assertEquals(0L, running.values.sum())
        }
    }

    @Test
    fun runningAccountsMatchFullRecompute() {
        val r = Random(11)
        val accounts = listOf("Cash", "Bank", "Card", "")
        val entries = mutableMapOf<String, Expense>()
        val running = mutableMapOf<String, Long>()
        fun entry(id: String) = Expense(
            id, "t", 1L + r.nextInt(100_000), "Food", 0, "", emptyMap(), emptyMap(), "PERSONAL", emptyList(), "a", 0,
            entryType = if (r.nextInt(3) == 0) EntryType.INCOME else EntryType.EXPENSE, account = accounts[r.nextInt(accounts.size)],
        )
        repeat(500) { step ->
            when (r.nextInt(3)) {
                0 -> { val e = entry("p$step"); entries[e.id] = e; add(running, Finance.accountImpact(e)) }
                1 -> entries.keys.randomOrNull(r)?.let { id ->
                    val old = entries.getValue(id); val new = entry(id); entries[id] = new
                    add(running, Balances.delta(Finance.accountImpact(new), Finance.accountImpact(old)))
                }
                2 -> entries.keys.randomOrNull(r)?.let { id ->
                    add(running, Balances.delta(emptyMap(), Finance.accountImpact(entries.remove(id))))
                }
            }
            assertEquals(Finance.accountTotals(entries.values.toList()), clean(running))
        }
        val accs = listOf(Account("1", "Cash", "cash", 5_000, 0), Account("2", "Bank", "bank", 0, 0))
        assertEquals(Finance.accountBalances(accs, entries.values.toList()), Finance.accountBalances(accs, clean(running)))
    }

    @Test
    fun everyPaymentCountsStraightAway() {
        // Payments no longer wait for the receiver to confirm; old PENDING ones count too.
        val s = Settlement("s", "a", "b", 100, "Cash", SettlementStatus.PENDING, "", emptyList(), 0)
        assert(Balances.impact(s) == mapOf("a" to 100L, "b" to -100L))
        assert(Balances.net(emptyList(), listOf(s)) == mapOf("a" to 100L, "b" to -100L))
    }

    @Test
    fun editingAPaymentMovesTotalsByTheDifference() {
        val e = Expense("e", "t", 1000, "Food", 0, "", mapOf("a" to 1000L), mapOf("a" to 500L, "b" to 500L), "EQUAL", emptyList(), "a", 0)
        val old = Settlement("s", "b", "a", 200, "Cash", SettlementStatus.CONFIRMED, "", emptyList(), 0, "b")
        // Edited: the amount was really 500, and someone else recorded the correction.
        val new = old.copy(amount = 500, updatedBy = "c", updatedAt = 1)
        val running = mutableMapOf<String, Long>()
        add(running, Balances.impact(e)); add(running, Balances.impact(old))
        add(running, Balances.delta(Balances.impact(new), Balances.impact(old)))
        assertEquals(clean(Balances.net(listOf(e), listOf(new))), clean(running))
        assertEquals(emptyMap<String, Long>(), clean(running)) // fully settled after the correction
        assert(new.edited && !old.edited)
    }

    private fun <T> Collection<T>.randomOrNull(r: Random): T? = if (isEmpty()) null else elementAt(r.nextInt(size))
}
