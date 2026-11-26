package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.Settlement
import com.shamoil.fairsplit.data.SettlementStatus

data class Transfer(val from: String, val to: String, val amount: Long)

object Balances {

    /**
     * Net position per person. Positive = others owe them; negative = they owe.
     * A confirmed settlement from A to B moves A up and B down.
     */
    fun net(expenses: List<Expense>, settlements: List<Settlement>): Map<String, Long> {
        val m = mutableMapOf<String, Long>()
        for (e in expenses) {
            e.payers.forEach { (u, a) -> m[u] = (m[u] ?: 0) + a }
            e.shares.forEach { (u, a) -> m[u] = (m[u] ?: 0) - a }
        }
        for (s in settlements) {
            if (s.status != SettlementStatus.CONFIRMED) continue
            m[s.from] = (m[s.from] ?: 0) + s.amount
            m[s.to] = (m[s.to] ?: 0) - s.amount
        }
        return m
    }

    /** Fewest-transfer plan: biggest debtor pays biggest creditor until everyone is even. */
    fun simplify(net: Map<String, Long>): List<Transfer> {
        val creditors = net.filterValues { it > 0 }.map { it.key to it.value }.toMutableList()
        val debtors = net.filterValues { it < 0 }.map { it.key to -it.value }.toMutableList()
        val out = mutableListOf<Transfer>()
        while (creditors.isNotEmpty() && debtors.isNotEmpty()) {
            creditors.sortWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
            debtors.sortWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
            val (c, ca) = creditors[0]
            val (d, da) = debtors[0]
            val x = minOf(ca, da)
            out += Transfer(d, c, x)
            if (ca == x) creditors.removeAt(0) else creditors[0] = c to (ca - x)
            if (da == x) debtors.removeAt(0) else debtors[0] = d to (da - x)
        }
        return out
    }

    /**
     * Who owes whom, pair by pair, without simplifying (Splitwise's "simplify debts" off).
     * Debts come from each expense separately (who was short owes who paid), so they stay
     * traceable to expenses and add up exactly to the same totals as [net].
     * Confirmed payments reduce the debt between those two people. Returns only positive debts.
     */
    fun pairwise(expenses: List<Expense>, settlements: List<Settlement>): List<Transfer> {
        val owe = mutableMapOf<kotlin.Pair<String, String>, Long>()
        fun add(from: String, to: String, amt: Long) {
            if (from == to || amt == 0L) return
            owe[from to to] = (owe[from to to] ?: 0L) + amt
        }
        for (e in expenses) {
            // Within one expense, match who's short against who's owed. This is exact to the
            // paisa on both sides, so pairwise debts always add up to the same totals as net().
            simplify(net(listOf(e), emptyList())).forEach { add(it.from, it.to, it.amount) }
        }
        settlements.filter { it.status == SettlementStatus.CONFIRMED }.forEach { add(it.to, it.from, it.amount) }
        val out = mutableListOf<Transfer>()
        val seen = mutableSetOf<kotlin.Pair<String, String>>()
        for ((k, v) in owe) {
            val (a, b) = k
            if (a to b in seen || b to a in seen) continue
            seen += a to b
            val net = v - (owe[b to a] ?: 0L)
            if (net > 0) out += Transfer(a, b, net) else if (net < 0) out += Transfer(b, a, -net)
        }
        return out.sortedWith(compareByDescending<Transfer> { it.amount }.thenBy { it.from }.thenBy { it.to })
    }

    /** How one expense moves everyone's net position: what they paid minus their share. */
    fun impact(e: Expense?): Map<String, Long> {
        if (e == null) return emptyMap()
        val m = mutableMapOf<String, Long>()
        e.payers.forEach { (u, a) -> m[u] = (m[u] ?: 0) + a }
        e.shares.forEach { (u, a) -> m[u] = (m[u] ?: 0) - a }
        return m
    }

    /** How one payment moves net positions. Only confirmed payments count. */
    fun impact(s: Settlement?): Map<String, Long> =
        if (s == null || s.status != SettlementStatus.CONFIRMED || s.from == s.to) emptyMap()
        else mapOf(s.from to s.amount, s.to to -s.amount)

    /** [after] minus [before], per key, without zero entries: the increments to apply to totals. */
    fun delta(after: Map<String, Long>, before: Map<String, Long>): Map<String, Long> =
        (after.keys + before.keys).associateWith { (after[it] ?: 0L) - (before[it] ?: 0L) }.filterValues { it != 0L }

    /** What [me] lent (+) or borrowed (−) on one expense. */
    fun myImpact(e: Expense, me: String): Long = (e.payers[me] ?: 0L) - (e.shares[me] ?: 0L)

    /** What [me] spends in total on this ledger: their own shares. */
    fun myShare(expenses: List<Expense>, me: String): Long = expenses.sumOf { it.shares[me] ?: 0 }
}
