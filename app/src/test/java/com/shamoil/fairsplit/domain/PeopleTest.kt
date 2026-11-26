package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Contact
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.ExpenseGroup
import com.shamoil.fairsplit.data.Flat
import com.shamoil.fairsplit.data.Guest
import com.shamoil.fairsplit.data.Member
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** People who aren't on FairSplit: guests in groups and private contacts. */
class PeopleTest {
    private val flat = Flat("f", "Flat", "a", "ABCDEF", listOf("a", "b", "c"))

    @Test fun groupEveryoneIsMembersPlusGuests() {
        val g = ExpenseGroup("g", "Trip", "home", listOf("a", "b", "gone"), false, false, null, false, 0,
            guests = mapOf("x1" to "Zara", "x0" to "Omar"))
        assertEquals(listOf("a", "b", "g_x0", "g_x1"), g.everyone(flat))
        // Guests never count as home members (so they can't be notified or join rules).
        assertEquals(listOf("a", "b"), g.members(flat))
    }

    @Test fun keysNeverClashWithUserIds() {
        assertTrue(Guest.isKey(Guest.keyOf("x")))
        assertTrue(Contact.isKey(Contact.keyOf("x")))
        assertFalse(Guest.isKey("a1B2c3D4e5F6g7H8i9J0k1L2m3N4")) // a Firebase user id
        assertFalse(Contact.isKey(Guest.keyOf("x")))
    }

    @Test fun guestsSplitAndSettleLikeAnyoneElse() {
        val people = listOf("a", "b", Guest.keyOf("z"))
        val shares = (Splits.equal(900, people) as SplitResult.Ok).shares
        val e = Expense("e", "Dinner", 900, "Food", 0, "", mapOf("a" to 900L), shares, "EQUAL", emptyList(), "a", 0)
        val net = Balances.net(listOf(e), emptyList())
        assertEquals(mapOf("a" to 600L, "b" to -300L, "g_z" to -300L), net)
        val plan = Balances.simplify(net)
        assertEquals(600L, plan.filter { it.to == "a" }.sumOf { it.amount })
    }

    @Test fun virtualPeopleAlwaysSayTheyAreVirtual() {
        val zara = Member(Guest.keyOf("x"), "Zara Khan", "", 0, "GUEST", 0, virtual = true)
        val ali = Member("uid", "Ali", "a@b.c", 0, "MEMBER", 0)
        assertEquals("Zara Khan (virtual)", zara.displayName)
        assertEquals("ZK", zara.initials) // the avatar keeps clean initials; the dashed ring marks it
        assertEquals("Ali", ali.displayName)
    }
}
