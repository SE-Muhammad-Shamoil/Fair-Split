package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Advance
import com.shamoil.fairsplit.data.Away
import com.shamoil.fairsplit.data.DutyLog
import com.shamoil.fairsplit.data.DutyType
import com.shamoil.fairsplit.data.Excuse
import com.shamoil.fairsplit.data.ExcuseStatus
import com.shamoil.fairsplit.data.Member
import com.shamoil.fairsplit.data.Slot
import kotlin.math.abs

data class DutyStats(
    /** fair share - done. Positive = owes turns. */
    val backlog: Map<String, Double>,
    val fairShare: Map<String, Double>,
    val done: Map<String, Int>,
    val lastDutyAt: Map<String, Long>,
    /** Times this person did a turn they weren't expected to do (unpaid). */
    val coversGiven: Map<String, Int>,
    /** Times someone else did this person's turn (unpaid). */
    val coversReceived: Map<String, Int>,
    /** Turns this person paid someone else to do. */
    val boughtOut: Map<String, Int>,
)

data class CoverPayment(val advanceId: String, val buyerId: String, val coverId: String)

data class Completion(val credits: List<String>, val payments: List<CoverPayment>, val slots: List<Slot>)

/**
 * Fair rotation for any duty. Each duty type is replayed on its own, so "Trash" and "Dishes"
 * keep separate backlogs.
 */
object Duty {

    fun isExcused(uid: String, at: Long, excuses: List<Excuse>) = excuses.any {
        it.uid == uid && it.status == ExcuseStatus.APPROVED && at in it.from..it.to
    }

    fun isAway(uid: String, at: Long, away: List<Away>) = away.any { it.uid == uid && at in it.from..it.to }

    /**
     * Replays every logged turn of one duty type in order. Each turn adds [DutyType.perTurn] to the
     * fair share, split between members who had joined and weren't on an approved excuse then.
     * Being away does NOT pause the share; only an excuse does.
     */
    fun stats(type: DutyType, members: List<Member>, logs: List<DutyLog>, excuses: List<Excuse>): DutyStats {
        val ids = members.map { it.uid }
        val fair = ids.associateWith { 0.0 }.toMutableMap()
        val done = ids.associateWith { 0 }.toMutableMap()
        val last = mutableMapOf<String, Long>()
        val given = ids.associateWith { 0 }.toMutableMap()
        val received = ids.associateWith { 0 }.toMutableMap()
        val bought = ids.associateWith { 0 }.toMutableMap()

        for (log in logs.filter { it.typeId == type.id }.sortedBy { it.at }) {
            val t = log.at
            val eligible = members.filter { it.joinedAt <= t && !isExcused(it.uid, t, excuses) }.map { it.uid }
            if (eligible.isNotEmpty()) {
                val each = type.perTurn.toDouble() / eligible.size
                eligible.forEach { fair[it] = (fair[it] ?: 0.0) + each }
            }
            log.credits.forEach { done[it] = (done[it] ?: 0) + 1 }
            log.doers.forEach { last[it] = maxOf(last[it] ?: 0L, t) }

            // Credits that went to someone who didn't do the work = paid cover for them.
            val paidFor = log.credits.filter { it !in log.doers }
            paidFor.forEach { bought[it] = (bought[it] ?: 0) + 1 }
            val unexpected = log.doers.filter { it !in log.expected }
            unexpected.drop(paidFor.size).forEach { given[it] = (given[it] ?: 0) + 1 }
            log.expected.filter { it !in log.doers && it !in paidFor }.forEach { received[it] = (received[it] ?: 0) + 1 }
        }
        val backlog = ids.associateWith { (fair[it] ?: 0.0) - (done[it] ?: 0) }
        return DutyStats(backlog, fair, done, last, given, received, bought)
    }

    /**
     * Who should do the next turn: available now, highest backlog first, then whoever has waited
     * longest. If that repeats the previous group exactly and the next person is nearly as behind,
     * they swap in.
     */
    fun nextUp(
        members: List<Member>,
        stats: DutyStats,
        now: Long,
        away: List<Away>,
        excuses: List<Excuse>,
        count: Int,
        lastGroup: Set<String> = emptySet(),
        exclude: Set<String> = emptySet(),
    ): List<String> {
        val candidates = members.map { it.uid }
            .filter { it !in exclude && !isAway(it, now, away) && !isExcused(it, now, excuses) }
            .sortedWith(
                compareByDescending<String> { stats.backlog[it] ?: 0.0 }
                    .thenBy { stats.lastDutyAt[it] ?: 0L }
                    .thenBy { it }
            )
        val pick = candidates.take(count).toMutableList()
        if (pick.size == count && candidates.size > count && pick.toSet() == lastGroup) {
            val lastPicked = stats.backlog[pick.last()] ?: 0.0
            val nextIn = stats.backlog[candidates[count]] ?: 0.0
            if (abs(lastPicked - nextIn) < 0.5) pick[pick.lastIndex] = candidates[count]
        }
        return pick
    }

    /** Builds slots for the expected people, marking those who have a buy-out advance. */
    fun slotsFor(expected: List<String>, advances: List<Advance>, buyoutGroups: Set<String>): List<Slot> =
        expected.map { uid ->
            val adv = advances
                .filter { it.buyerId == uid && it.remaining > 0 && it.groupId in buyoutGroups }
                .minByOrNull { it.createdAt }
            Slot(assignee = uid, advanceId = adv?.id)
        }

    /**
     * Works out credit when a turn is marked done.
     * - Anyone who did it gets the credit.
     * - If someone who wasn't expected did it in place of an expected person who has a buy-out
     *   advance, that's paid cover: the buyer gets the credit and the coverer gets paid.
     * - If one person did it alone (and it wasn't paid cover), they get [soloCredit] turns.
     */
    fun complete(expected: List<Slot>, doers: List<String>, soloCredit: Int): Completion {
        val distinct = doers.distinct()
        val extras = distinct.filter { d -> expected.none { it.assignee == d } }.toMutableList()
        val slots = expected.map { slot ->
            if (slot.advanceId != null && slot.assignee !in distinct && extras.isNotEmpty()) {
                slot.copy(coverBy = extras.removeAt(0))
            } else slot
        }
        val credits = mutableListOf<String>()
        val payments = mutableListOf<CoverPayment>()
        for (d in distinct) {
            val paid = slots.firstOrNull { it.coverBy == d }
            if (paid != null) {
                credits += paid.assignee
                payments += CoverPayment(paid.advanceId!!, paid.assignee, d)
            } else {
                credits += d
            }
        }
        if (distinct.size == 1 && payments.isEmpty()) {
            return Completion(List(soloCredit.coerceIn(1, 2)) { distinct[0] }, payments, slots)
        }
        return Completion(credits, payments, slots)
    }
}
