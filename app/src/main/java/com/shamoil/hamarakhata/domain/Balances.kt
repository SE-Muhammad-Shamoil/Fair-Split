package com.shamoil.hamarakhata.domain

import com.shamoil.hamarakhata.data.Expense
import com.shamoil.hamarakhata.data.Settlement
import com.shamoil.hamarakhata.data.SettlementStatus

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

    /** What [me] spends in total on this ledger: their own shares. */
    fun myShare(expenses: List<Expense>, me: String): Long = expenses.sumOf { it.shares[me] ?: 0 }
}
