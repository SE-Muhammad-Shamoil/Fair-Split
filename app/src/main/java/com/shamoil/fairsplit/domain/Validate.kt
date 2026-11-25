package com.shamoil.fairsplit.domain

/**
 * Length and range limits. The same limits are enforced again in firestore.rules, so a modified
 * client can't bypass them.
 */
object Limits {
    const val NAME = 40
    const val HOME = 40
    const val CATEGORY = 24
    const val TITLE = 80
    const val NOTE = 500
    const val REASON = 300
    const val MEMBERS = 50
    const val ATTACHMENTS = 10
    /** Largest single amount: Rs 1 billion, in paisa. */
    const val MAX_AMOUNT = 100_000_000_000L
}

/**
 * Input checks for everything a person types. FairSplit has no SQL database, so there is nothing
 * to inject into, but text still ends up on other people's screens and in CSV exports. So:
 * - control characters and bidi overrides (used to disguise text) are stripped,
 * - lengths are capped,
 * - CSV cells are escaped so a value like "=HYPERLINK(...)" can't run as a formula in a
 *   spreadsheet (CSV injection).
 */
object Validate {
    private val control = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\u202A-\\u202E\\u2066-\\u2069\\u200E\\u200F]")

    /** Removes control and direction-override characters, trims, and collapses runs of spaces. */
    fun clean(s: String, keepNewlines: Boolean = false): String {
        var t = s.replace(control, "")
        t = if (keepNewlines) t.replace(Regex("[ \\t]+"), " ") else t.replace(Regex("\\s+"), " ")
        return t.trim()
    }

    /** Error message for a short name (person, home, category, group), or null when fine. */
    fun name(s: String, what: String = "name", max: Int = Limits.NAME): String? {
        val t = clean(s)
        return when {
            t.isEmpty() -> "Enter a $what"
            t.length > max -> "Keep the $what under $max characters"
            t.any { it == '<' || it == '>' || it == '/' } -> "The $what can't contain <, > or /"
            else -> null
        }
    }

    fun title(s: String): String? {
        val t = clean(s)
        return when {
            t.isEmpty() -> "Enter what it was for"
            t.length > Limits.TITLE -> "Keep it under ${Limits.TITLE} characters"
            else -> null
        }
    }

    /** Error for an amount in paisa, or null when it's between Rs 0.01 and the maximum. */
    fun amount(paisa: Long?): String? = when {
        paisa == null || paisa <= 0 -> "Enter an amount"
        paisa > Limits.MAX_AMOUNT -> "That amount is too large"
        else -> null
    }

    fun inviteCode(s: String): Boolean = s.length == 6 && s.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" }

    /** Escapes one CSV cell: quotes it and neutralises formula-starting characters. */
    fun csvCell(value: String): String {
        var v = clean(value, keepNewlines = true)
        if (v.isNotEmpty() && v[0] in "=+-@\t\r") v = "'$v"
        return "\"" + v.replace("\"", "\"\"") + "\""
    }
}
