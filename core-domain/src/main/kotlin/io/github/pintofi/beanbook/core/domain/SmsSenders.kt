package io.github.pintofi.beanbook.core.domain

/** The senders whose texts are read, those switched [off] for now, and whether reading is on at all. */
data class SmsSenders(
    val enabled: Boolean = false,
    val senders: List<String> = emptyList(),
    val off: Set<String> = emptySet(),
) {
    /** The senders whose texts are read while reading is on. */
    val active: List<String> get() = senders - off
}

/**
 * Which texts are read. A text is read only when it comes from a sender the person chose, and never when it carries
 * a one-time code.
 */
object SmsSenderRules {
    const val MAX_SENDERS = 20
    const val MAX_SENDER = 30

    private val CODE_AFTER_WORD = Regex(
        "(?i)\\b(otp|one[- ]?time (?:password|code|pin)|verification code|security code|passcode|password|pin|cvv)\\b" +
            // A line break may stand between the word and its code, but not one that ends a sentence.
            "(?:[^\\d\\n]{0,20}|[^\\d\\n.!?]{0,12}\\n\\s*)\\d{4,8}\\b",
    )
    private val CODE_BEFORE_WORD = Regex(
        "(?i)\\b\\d{4,8}\\s+(?:is|=|as)\\s+(?:your|the|ur)\\b(?:[^.!?]|\\.(?=\\w)){0,30}?" +
            "\\b(otp|one[- ]?time|verification|security code|passcode|password|pin)\\b",
    )

    /**
     * The sender as it is kept, or null when it cannot be one: nothing, too long, or holding a control or invisible
     * format character. Letters, digits, spaces and every symbol are fine, since a sender may be any text.
     */
    fun clean(typed: String): String? = typed.trim().takeIf { name ->
        name.isNotEmpty() && name.length <= MAX_SENDER &&
            name.none { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }
    }

    /**
     * Whether [address] is one of [chosen]. Banks send from names such as `VM-HDFCBK` or `AD-HDFCBK-S`: the chosen
     * name matches the whole address or one whole piece between dashes, so `HDFCBK` matches both and never `HDFC`,
     * or a name that merely contains it. Case does not matter.
     */
    fun matches(chosen: List<String>, address: String?): Boolean {
        val from = address?.trim().orEmpty()
        if (from.isEmpty()) return false
        val pieces = from.split('-')
        return chosen.any { name -> name.equals(from, ignoreCase = true) || pieces.any { it.equals(name, true) } }
    }

    /**
     * Whether [text] carries a one-time code: a code word followed by 4 to 8 digits ("Your OTP is 482913"), or such
     * digits followed by "is your OTP". A line that only warns ("Never share your OTP") has no code and is not one.
     */
    fun carriesCode(text: String): Boolean =
        CODE_AFTER_WORD.containsMatchIn(text) || CODE_BEFORE_WORD.containsMatchIn(text)

    /** Whether a text from [address] is read with the layouts: the sender is checked, then the code guard. */
    fun shouldRead(rules: SmsSenders, address: String?, text: String): Boolean =
        rules.enabled && matches(rules.active, address) && !carriesCode(text)
}
