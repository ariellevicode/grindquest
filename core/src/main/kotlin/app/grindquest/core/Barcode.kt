package app.grindquest.core

/** The number under a barcode on food: 8, 12, 13 or 14 digits, the last one a check on the others. */
object Barcode {
    /** The number in the one form it is kept in, or null when it can't be a food's barcode. */
    fun clean(text: String): String? {
        val digits = text.filterNot { it == ' ' || it == '-' }
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
        // The short American form is the long one without its first zero.
        val code = if (digits.length == 12) "0$digits" else if (digits.length == 14 && digits[0] == '0') digits.drop(1) else digits
        return code.takeIf { it.length in setOf(8, 13, 14) && checks(it) }
    }

    /** Printed by the shop itself, on cheese from the counter for one. The number holds the weight or price, so the next pack has another. */
    fun ofShop(code: String): Boolean = code.length == 13 && code[0] == '2'

    /** Whether someone typing in the search field is typing a barcode. */
    fun looksLike(text: String): Boolean = text.count { it in '0'..'9' } >= 8 && text.all { it in '0'..'9' || it == ' ' || it == '-' }

    private fun checks(code: String): Boolean {
        val sum = code.dropLast(1).reversed().mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 3 else 1 }.sum()
        return (10 - sum % 10) % 10 == code.last() - '0'
    }
}
