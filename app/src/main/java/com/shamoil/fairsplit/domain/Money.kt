package com.shamoil.fairsplit.domain

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object Money {
    private val fmt = NumberFormat.getIntegerInstance(Locale.US)

    /** Symbol for the home's currency; set when the home loads. */
    @Volatile var symbol: String = "Rs"

    /** 123456 paisa -> "Rs 1,234.56"; whole rupees drop the decimals. */
    fun format(paisa: Long, signed: Boolean = false): String {
        val sign = when {
            paisa < 0 -> "− "
            signed && paisa > 0 -> "+ "
            else -> ""
        }
        val a = abs(paisa)
        val rupees = fmt.format(a / 100)
        val p = a % 100
        return if (p == 0L) "$sign$symbol $rupees" else "$sign$symbol $rupees.${p.toString().padStart(2, '0')}"
    }

    /** "1,234.5" -> 123450. Returns null when it isn't a positive number. */
    fun parse(text: String): Long? {
        val clean = text.replace(",", "").trim()
        if (clean.isEmpty()) return null
        val v = clean.toDoubleOrNull() ?: return null
        if (v < 0 || v.isNaN() || v.isInfinite()) return null
        return (v * 100).roundToLong()
    }

    fun toInput(paisa: Long): String =
        if (paisa % 100 == 0L) (paisa / 100).toString() else "%.2f".format(Locale.US, paisa / 100.0)
}
