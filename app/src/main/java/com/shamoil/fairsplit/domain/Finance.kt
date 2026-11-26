package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Account
import com.shamoil.fairsplit.data.Budget
import com.shamoil.fairsplit.data.EntryType
import com.shamoil.fairsplit.data.Expense

data class MonthSummary(val income: Long, val spent: Long) {
    val left: Long get() = income - spent
    /** Share of income not spent, 0..1 (0 when there's no income). */
    val savingsRate: Double get() = if (income <= 0) 0.0 else (left.toDouble() / income).coerceIn(-1.0, 1.0)
}

data class BudgetLine(val category: String, val limit: Long, val spent: Long) {
    val left: Long get() = limit - spent
    val fraction: Float get() = if (limit <= 0) 0f else (spent.toFloat() / limit)
    val over: Boolean get() = spent > limit
}

/** Personal finance maths: pure functions, unit-tested. */
object Finance {
    /** Categories the 50/30/20 rule treats as needs; anything else (but Savings) is a want. */
    val NEEDS = setOf("Rent", "Electricity", "Gas", "Internet", "Groceries", "Water", "Transport", "Health", "Maintenance")
    const val SAVINGS = "Savings"

    fun inRange(e: Expense, from: Long, until: Long) = e.date in from until until

    fun summary(entries: List<Expense>, from: Long, until: Long): MonthSummary {
        val m = entries.filter { inRange(it, from, until) }
        return MonthSummary(
            income = m.filter { it.entryType == EntryType.INCOME }.sumOf { it.amount },
            spent = m.filter { it.entryType != EntryType.INCOME }.sumOf { it.amount },
        )
    }

    fun spentByCategory(entries: List<Expense>, from: Long, until: Long): List<Pair<String, Long>> =
        entries.filter { inRange(it, from, until) && it.entryType != EntryType.INCOME }
            .groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }.map { it.key to it.value }

    /** Each budgeted category with what was spent against it this period, most-used first. */
    fun budgetLines(budgets: List<Budget>, entries: List<Expense>, from: Long, until: Long): List<BudgetLine> {
        val spent = spentByCategory(entries, from, until).toMap()
        return budgets.filter { it.limit > 0 }
            .map { BudgetLine(it.category, it.limit, spent[it.category] ?: 0L) }
            .sortedByDescending { it.fraction }
    }

    /** Money left to allot in the split: income minus everything allotted. Can be negative. */
    fun unallotted(income: Long, allotted: Map<String, Long>): Long = income - allotted.values.filter { it > 0 }.sum()

    /**
     * The 50/30/20 rule: 50% of income shared equally across the chosen needs, 30% across wants,
     * 20% to Savings. Uses exact largest-remainder splitting so it always adds up to the income.
     */
    fun split503020(income: Long, categories: List<String>): Map<String, Long> {
        if (income <= 0) return emptyMap()
        val cats = categories.filter { it != SAVINGS }
        val needs = cats.filter { it in NEEDS }
        val wants = cats.filter { it !in NEEDS }
        val parts = Splits.byWeights(income, mapOf("n" to 50.0, "w" to 30.0, "s" to 20.0))
        val out = mutableMapOf<String, Long>()
        fun spread(amount: Long, into: List<String>, fallback: String) {
            if (into.isEmpty()) { out[fallback] = (out[fallback] ?: 0) + amount; return }
            Splits.byWeights(amount, into.associateWith { 1.0 }).forEach { (k, v) -> out[k] = (out[k] ?: 0) + v }
        }
        spread(parts.getValue("n"), needs, SAVINGS)
        spread(parts.getValue("w"), wants, SAVINGS)
        out[SAVINGS] = (out[SAVINGS] ?: 0) + parts.getValue("s")
        return out
    }

    /** Converts a percentage of income to paisa, rounded down so a 100% plan never overshoots. */
    fun percentOf(income: Long, percent: Double): Long =
        if (income <= 0 || percent <= 0) 0
        // Exact decimal maths: 33.333% of 1,000.00 is 333.33, not 333.32 from binary rounding.
        else java.math.BigDecimal(income).multiply(java.math.BigDecimal.valueOf(percent.coerceAtMost(100.0)))
            .divide(java.math.BigDecimal(100), 0, java.math.RoundingMode.DOWN).toLong()

    /** Opening balance plus income minus spending recorded against each account. */
    /** How one entry moves its account: income adds, spending takes away. */
    fun accountImpact(e: Expense?): Map<String, Long> =
        if (e == null || e.account.isEmpty()) emptyMap()
        else mapOf(e.account to if (e.entryType == EntryType.INCOME) e.amount else -e.amount)

    /** Running movement per account over all [entries] (what the stored totals should equal). */
    fun accountTotals(entries: List<Expense>): Map<String, Long> {
        val m = mutableMapOf<String, Long>()
        entries.forEach { e -> accountImpact(e).forEach { (k, v) -> m[k] = (m[k] ?: 0) + v } }
        return m.filterValues { it != 0L }
    }

    /** Balances from stored running totals, so the full history doesn't have to be loaded. */
    fun accountBalances(accounts: List<Account>, totals: Map<String, Long>): Map<String, Long> =
        accounts.associate { it.name to it.opening + (totals[it.name] ?: 0L) }

    fun accountBalances(accounts: List<Account>, entries: List<Expense>): Map<String, Long> =
        accounts.associate { a ->
            val mine = entries.filter { it.account == a.name }
            a.name to (a.opening + mine.filter { it.entryType == EntryType.INCOME }.sumOf { it.amount } -
                mine.filter { it.entryType != EntryType.INCOME }.sumOf { it.amount })
        }
}
