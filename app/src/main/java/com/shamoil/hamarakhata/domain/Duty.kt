package com.shamoil.hamarakhata.domain

import com.shamoil.hamarakhata.data.Advance
import com.shamoil.hamarakhata.data.Away
import com.shamoil.hamarakhata.data.Excuse
import com.shamoil.hamarakhata.data.ExcuseStatus
import com.shamoil.hamarakhata.data.Member
import com.shamoil.hamarakhata.data.RequestStatus
import com.shamoil.hamarakhata.data.Slot
import com.shamoil.hamarakhata.data.WaterRequest
import kotlin.math.abs

const val SLOTS_PER_DUTY = 2

data class DutyStats(
    /** fair share - done. Positive = owes duties. */
    val backlog: Map<String, Double>,
    val fairShare: Map<String, Double>,
    val done: Map<String, Int>,
    val lastDutyAt: Map<String, Long>,
    /** Times this person did a duty they weren't assigned (unpaid). */
    val coversGiven: Map<String, Int>,
    /** Times someone else did this person's duty (unpaid). */
    val coversReceived: Map<String, Int>,
    /** Slots this person paid someone else to do. */
    val boughtOut: Map<String, Int>,
)

data class CoverPayment(val advanceId: String, val buyerId: String, val coverId: String)

data class Completion(val credits: List<String>, val payments: List<CoverPayment>)

object Duty {

    fun isExcused(uid: String, at: Long, excuses: List<Excuse>) = excuses.any {
        it.uid == uid && it.status == ExcuseStatus.APPROVED && at in it.from..it.to
    }

    fun isAway(uid: String, at: Long, away: List<Away>) = away.any { it.uid == uid && at in it.from..it.to }

    /**
     * Replays every finished duty in order. Each duty adds 2 slots of "fair share", split
     * between the members who were eligible at that moment: joined already and not on an
     * approved excuse. Being away does NOT stop the share from growing; only an excuse does.
     */
    fun stats(members: List<Member>, requests: List<WaterRequest>, excuses: List<Excuse>): DutyStats {
        val ids = members.map { it.uid }
        val fair = ids.associateWith { 0.0 }.toMutableMap()
        val done = ids.associateWith { 0 }.toMutableMap()
        val last = mutableMapOf<String, Long>()
        val given = ids.associateWith { 0 }.toMutableMap()
        val received = ids.associateWith { 0 }.toMutableMap()
        val bought = ids.associateWith { 0 }.toMutableMap()

        val finished = requests.filter { it.status == RequestStatus.DONE }.sortedBy { it.completedAt }
        for (r in finished) {
            val t = r.completedAt
            val eligible = members.filter { it.joinedAt <= t && !isExcused(it.uid, t, excuses) }.map { it.uid }
            if (eligible.isNotEmpty()) {
                val each = SLOTS_PER_DUTY.toDouble() / eligible.size
                eligible.forEach { fair[it] = (fair[it] ?: 0.0) + each }
            }
            r.credits.forEach { done[it] = (done[it] ?: 0) + 1 }
            r.doers.forEach { last[it] = maxOf(last[it] ?: 0L, t) }

            val assignees = r.slots.map { it.assignee }.toSet()
            val paid = r.slots.filter { it.advanceId != null && it.coverBy != null && it.coverBy in r.doers }
            paid.forEach { bought[it.assignee] = (bought[it.assignee] ?: 0) + 1 }
            val paidCoverers = paid.mapNotNull { it.coverBy }.toSet()
            r.doers.filter { it !in assignees && it !in paidCoverers }.forEach { given[it] = (given[it] ?: 0) + 1 }
            val paidBuyers = paid.map { it.assignee }.toSet()
            assignees.filter { it !in r.doers && it !in paidBuyers }.forEach { received[it] = (received[it] ?: 0) + 1 }
        }
        val backlog = ids.associateWith { (fair[it] ?: 0.0) - (done[it] ?: 0) }
        return DutyStats(backlog, fair, done, last, given, received, bought)
    }

    /**
     * The two people who should go next: available now, highest backlog first, then whoever
     * has waited longest since their last duty. If that would repeat the previous pair and a
     * third person is nearly as behind, the third person goes instead.
     */
    fun nextUp(
        members: List<Member>,
        stats: DutyStats,
        now: Long,
        away: List<Away>,
        excuses: List<Excuse>,
        exclude: Set<String> = emptySet(),
        lastPair: Set<String> = emptySet(),
        count: Int = SLOTS_PER_DUTY,
    ): List<String> {
        val candidates = members.map { it.uid }
            .filter { it !in exclude && !isAway(it, now, away) && !isExcused(it, now, excuses) }
            .sortedWith(
                compareByDescending<String> { stats.backlog[it] ?: 0.0 }
                    .thenBy { stats.lastDutyAt[it] ?: 0L }
                    .thenBy { it }
            )
        val pick = candidates.take(count).toMutableList()
        if (count == 2 && pick.size == 2 && candidates.size > 2 && pick.toSet() == lastPair) {
            val second = stats.backlog[pick[1]] ?: 0.0
            val third = stats.backlog[candidates[2]] ?: 0.0
            if (abs(second - third) < 0.5) pick[1] = candidates[2]
        }
        return pick
    }

    /** Builds the slots for new assignees, turning a slot into paid cover when they have an advance. */
    fun slotsFor(assignees: List<String>, advances: List<Advance>, buyoutGroups: Set<String>): List<Slot> =
        assignees.map { uid ->
            val adv = advances
                .filter { it.buyerId == uid && it.remaining > 0 && it.groupId in buyoutGroups }
                .minByOrNull { it.createdAt }
            Slot(assignee = uid, advanceId = adv?.id)
        }

    /**
     * Who gets credit when a duty is marked done.
     * - A person covering a paid slot earns money, and the buyer gets the credit.
     * - Anyone else who did the work gets the credit themselves.
     * - If one person did it alone (and it wasn't paid cover), they get [soloCredit] slots.
     */
    fun complete(slots: List<Slot>, doers: List<String>, soloCredit: Int): Completion {
        val credits = mutableListOf<String>()
        val payments = mutableListOf<CoverPayment>()
        val distinct = doers.distinct()
        for (d in distinct) {
            val paid = slots.firstOrNull { it.coverBy == d && it.advanceId != null && it.coverBy != it.assignee }
            if (paid != null) {
                credits += paid.assignee
                payments += CoverPayment(paid.advanceId!!, paid.assignee, d)
            } else {
                credits += d
            }
        }
        if (distinct.size == 1 && payments.isEmpty()) {
            return Completion(List(soloCredit.coerceIn(1, 2)) { distinct[0] }, payments)
        }
        return Completion(credits, payments)
    }
}
