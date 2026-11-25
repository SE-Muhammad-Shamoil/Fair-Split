package com.shamoil.fairsplit.domain

import kotlin.math.roundToLong

/**
 * A tiny calculator for amount fields: "250+130*2" → 510.
 *
 * Hand-written recursive-descent parser. It understands only digits, one decimal point per
 * number, + - * / (also × ÷ −), brackets and spaces, and it never evaluates input as code.
 * Length and nesting are capped so a hostile string can't make it slow or crash it.
 */
object Calc {
    const val MAX_LENGTH = 64
    const val MAX_DEPTH = 8

    /** True if the text has an operator, so it's worth showing a live "= result". */
    fun isExpression(text: String): Boolean = text.trim().drop(1).any { it in "+-*/×÷−()" }

    /** Evaluates to paisa, or null if the text isn't a valid, positive, finite amount. */
    fun toPaisa(text: String): Long? {
        val v = evaluate(text) ?: return null
        if (v.isNaN() || v.isInfinite() || v < 0) return null
        val paisa = (v * 100).roundToLong()
        return if (paisa > Limits.MAX_AMOUNT) null else paisa
    }

    fun evaluate(text: String): Double? {
        val t = text.replace(",", "").replace('×', '*').replace('÷', '/').replace('−', '-').replace(" ", "")
        if (t.isEmpty() || t.length > MAX_LENGTH) return null
        if (t.any { it !in "0123456789.+-*/()" }) return null
        return try {
            val p = Parser(t)
            val v = p.expr(0)
            if (p.pos != t.length) null else v
        } catch (e: Exception) { null }
    }

    private class Parser(val s: String) {
        var pos = 0

        fun expr(depth: Int): Double {
            var v = term(depth)
            while (pos < s.length && (s[pos] == '+' || s[pos] == '-')) {
                val op = s[pos++]
                val r = term(depth)
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        fun term(depth: Int): Double {
            var v = factor(depth)
            while (pos < s.length && (s[pos] == '*' || s[pos] == '/')) {
                val op = s[pos++]
                val r = factor(depth)
                v = if (op == '*') v * r else {
                    if (r == 0.0) throw ArithmeticException("divide by zero")
                    v / r
                }
            }
            return v
        }

        fun factor(depth: Int): Double {
            if (depth > MAX_DEPTH) throw IllegalArgumentException("too deep")
            if (pos >= s.length) throw IllegalArgumentException("unexpected end")
            return when (s[pos]) {
                '-' -> { pos++; -factor(depth + 1) }
                '+' -> { pos++; factor(depth + 1) }
                '(' -> {
                    pos++
                    val v = expr(depth + 1)
                    if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("missing )")
                    pos++
                    v
                }
                else -> number()
            }
        }

        fun number(): Double {
            val start = pos
            var dots = 0
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                if (s[pos] == '.') dots++
                pos++
            }
            if (start == pos || dots > 1) throw IllegalArgumentException("bad number")
            return s.substring(start, pos).toDouble()
        }
    }
}
