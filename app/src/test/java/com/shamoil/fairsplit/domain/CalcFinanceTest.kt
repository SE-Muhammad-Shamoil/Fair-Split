package com.shamoil.fairsplit.domain

import com.shamoil.fairsplit.data.Account
import com.shamoil.fairsplit.data.Budget
import com.shamoil.fairsplit.data.EntryType
import com.shamoil.fairsplit.data.Expense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    @Test fun basicArithmetic() {
        assertEquals(51000L, Calc.toPaisa("250+130*2"))
        assertEquals(76000L, Calc.toPaisa("(250+130)*2"))
        assertEquals(33333L, Calc.toPaisa("1000/3"))
        assertEquals(15000L, Calc.toPaisa("200-50"))
        assertEquals(1250L, Calc.toPaisa("12.5"))
    }

    @Test fun unicodeOperatorsAndCommas() {
        assertEquals(51000L, Calc.toPaisa("250 + 130 × 2"))
        assertEquals(50000L, Calc.toPaisa("1,000 ÷ 2"))
        assertEquals(15000L, Calc.toPaisa("200 − 50"))
    }

    @Test fun precedenceAndUnary() {
        assertEquals(700L, Calc.toPaisa("1+2*3"))
        assertEquals(500L, Calc.toPaisa("-5+10"))
        assertEquals(900L, Calc.toPaisa("--9"))
    }

    @Test fun rejectsBadInput() {
        assertNull(Calc.toPaisa(""))
        assertNull(Calc.toPaisa("abc"))
        assertNull(Calc.toPaisa("2+"))
        assertNull(Calc.toPaisa("(2+3"))
        assertNull(Calc.toPaisa("1.2.3"))
        assertNull(Calc.toPaisa("5/0"))
        assertNull(Calc.toPaisa("10-20"))          // negative totals aren't amounts
        assertNull(Calc.toPaisa("java.lang.System.exit(0)"))
        assertNull(Calc.toPaisa("1".repeat(65)))   // too long
        assertNull(Calc.toPaisa("((((((((((1))))))))))")) // too deep
        assertNull(Calc.toPaisa("9999999999999"))  // above the maximum
    }

    @Test fun isExpressionOnlyWithOperators() {
        assertTrue(Calc.isExpression("1+2"))
        assertTrue(!Calc.isExpression("123"))
        assertTrue(!Calc.isExpression("-5"))
    }

    @Test fun fuzzNeverThrows() {
        val chars = "0123456789.+-*/()×÷−, "
        val r = java.util.Random(7)
        repeat(5000) {
            val s = (1..r.nextInt(30)).map { chars[r.nextInt(chars.length)] }.joinToString("")
            Calc.toPaisa(s) // must not throw
        }
    }
}

class FinanceTest {
    private fun e(amount: Long, cat: String, type: String = EntryType.EXPENSE, at: Long = 100, account: String = "Cash") =
        Expense("id$amount$cat$at", "t", amount, cat, at, "", mapOf("u" to amount), mapOf("u" to amount), "PERSONAL", emptyList(), "u", 0, entryType = type, account = account)

    @Test fun monthSummary() {
        val list = listOf(e(100_000, "Salary", EntryType.INCOME), e(20_000, "Food"), e(30_000, "Rent"), e(5_000, "Food", at = 999_999))
        val s = Finance.summary(list, 0, 1000)
        assertEquals(100_000L, s.income)
        assertEquals(50_000L, s.spent)
        assertEquals(50_000L, s.left)
        assertEquals(0.5, s.savingsRate, 1e-9)
    }

    @Test fun savingsRateWithoutIncomeIsZero() {
        assertEquals(0.0, Finance.summary(listOf(e(500, "Food")), 0, 1000).savingsRate, 0.0)
    }

    @Test fun budgetLinesTrackOverspend() {
        val lines = Finance.budgetLines(listOf(Budget("Food", 10_000), Budget("Rent", 50_000)), listOf(e(12_000, "Food"), e(50_000, "Rent")), 0, 1000)
        val food = lines.first { it.category == "Food" }
        assertTrue(food.over)
        assertEquals(-2_000L, food.left)
        assertEquals("Food", lines.first().category) // most used first
    }

    @Test fun split503020AddsUpExactly() {
        val cats = listOf("Rent", "Groceries", "Electricity", "Food", "Fun", "Shopping", "Savings")
        for (income in listOf(100_000L, 99_999L, 1L, 7L, 123_456_789L)) {
            val plan = Finance.split503020(income, cats)
            assertEquals("income $income", income, plan.values.sum())
        }
        val plan = Finance.split503020(100_000, cats)
        assertEquals(20_000L, plan["Savings"])
        assertEquals(50_000L, plan.filterKeys { it in Finance.NEEDS }.values.sum())
    }

    @Test fun split503020WithNoWantsSendsThemToSavings() {
        val plan = Finance.split503020(100_000, listOf("Rent"))
        assertEquals(50_000L, plan["Rent"])
        assertEquals(50_000L, plan["Savings"])
    }

    @Test fun unallottedAndPercent() {
        assertEquals(10_000L, Finance.unallotted(100_000, mapOf("A" to 60_000, "B" to 30_000)))
        assertEquals(-5_000L, Finance.unallotted(100_000, mapOf("A" to 105_000)))
        assertEquals(33_333L, Finance.percentOf(100_000, 33.333))
        assertEquals(100_000L, Finance.percentOf(100_000, 150.0))
        assertEquals(0L, Finance.percentOf(0, 50.0))
    }

    @Test fun accountBalances() {
        val acc = listOf(Account("1", "Cash", "cash", 5_000, 0), Account("2", "Bank", "bank", 0, 0))
        val entries = listOf(e(10_000, "Salary", EntryType.INCOME, account = "Bank"), e(2_000, "Food", account = "Cash"), e(3_000, "Rent", account = "Bank"))
        val b = Finance.accountBalances(acc, entries)
        assertEquals(3_000L, b["Cash"])
        assertEquals(7_000L, b["Bank"])
    }
}
