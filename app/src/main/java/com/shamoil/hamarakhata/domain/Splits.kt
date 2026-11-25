package com.shamoil.hamarakhata.domain

import kotlin.math.floor

enum class SplitType(val label: String) {
    EQUAL("Equal"), EXACT("Exact"), PERCENT("%"), SHARES("Shares"), ITEMS("Items")
}

data class ItemLine(val name: String, val amount: Long, val members: List<String>)

sealed class SplitResult {
    data class Ok(val shares: Map<String, Long>) : SplitResult()
    data class Error(val message: String) : SplitResult()
}

/**
 * Turns a total into per-person shares, in paisa. Every function returns shares that add up
 * exactly to the total: leftover paisa go to people in a fixed order, so every phone gets
 * the same answer.
 */
object Splits {

    fun equal(total: Long, members: List<String>): SplitResult {
        if (members.isEmpty()) return SplitResult.Error("Pick at least one person")
        return SplitResult.Ok(byWeights(total, members.associateWith { 1.0 }))
    }

    fun exact(total: Long, amounts: Map<String, Long>): SplitResult {
        val used = amounts.filterValues { it > 0 }
        if (used.isEmpty()) return SplitResult.Error("Enter at least one amount")
        val sum = used.values.sum()
        if (sum != total) {
            val diff = total - sum
            return SplitResult.Error(
                if (diff > 0) "${Money.format(diff)} still to assign" else "${Money.format(-diff)} over the total"
            )
        }
        return SplitResult.Ok(used)
    }

    fun percent(total: Long, percents: Map<String, Double>): SplitResult {
        val used = percents.filterValues { it > 0 }
        if (used.isEmpty()) return SplitResult.Error("Enter at least one percentage")
        val sum = used.values.sum()
        if (kotlin.math.abs(sum - 100.0) > 0.01) return SplitResult.Error("Percentages add up to ${"%.1f".format(sum)}%, not 100%")
        return SplitResult.Ok(byWeights(total, used))
    }

    fun shares(total: Long, shares: Map<String, Int>): SplitResult {
        val used = shares.filterValues { it > 0 }
        if (used.isEmpty()) return SplitResult.Error("Give at least one person a share")
        return SplitResult.Ok(byWeights(total, used.mapValues { it.value.toDouble() }))
    }

    /** Each item is split equally between its own people. The total is the sum of items. */
    fun items(lines: List<ItemLine>): SplitResult {
        if (lines.isEmpty()) return SplitResult.Error("Add at least one item")
        val out = mutableMapOf<String, Long>()
        lines.forEachIndexed { i, line ->
            if (line.amount <= 0) return SplitResult.Error("Item ${i + 1} needs an amount")
            if (line.members.isEmpty()) return SplitResult.Error("Item ${i + 1} needs at least one person")
            val r = equal(line.amount, line.members) as SplitResult.Ok
            r.shares.forEach { (k, v) -> out[k] = (out[k] ?: 0) + v }
        }
        return SplitResult.Ok(out)
    }

    /** Largest-remainder split. Ties go to the uid that sorts first. */
    fun byWeights(total: Long, weights: Map<String, Double>): Map<String, Long> {
        val sumW = weights.values.sum()
        if (sumW <= 0) return emptyMap()
        val raw = weights.mapValues { total * it.value / sumW }
        val base = raw.mapValues { floor(it.value).toLong() }.toMutableMap()
        var left = total - base.values.sum()
        val order = raw.entries.sortedWith(
            compareByDescending<Map.Entry<String, Double>> { it.value - floor(it.value) }.thenBy { it.key }
        )
        var i = 0
        while (left > 0 && order.isNotEmpty()) {
            val k = order[i % order.size].key
            base[k] = base.getValue(k) + 1
            left--
            i++
        }
        return base
    }

    /** Payers default to one person paying everything. */
    fun singlePayer(uid: String, total: Long) = mapOf(uid to total)
}
