package io.github.pintofi.beanbook.core.domain

/** What a piece of a sample message stands for in a layout. TEXT is fixed words that must be there. */
enum class Role { TEXT, AMOUNT, PAYEE, DATE, SKIP }

/** One tappable piece of a sample message; [spaceBefore] is whether it had a space in front of it. */
data class Chip(val text: String, val spaceBefore: Boolean)

/** A layout in the making: the template the taps came to, and the amount and date text the styles are read from. */
data class Assembled(val template: String, val amountText: String?, val dateText: String?)

/**
 * Turns a sample message and the person's taps into a layout. The message is cut into pieces (a number is a piece
 * of its own, so "Rs.450.00" is "Rs." and "450.00"); each piece is marked as an amount, a payee, a date, "any
 * text here" or fixed words. Pieces next to each other with the same mark become one blank.
 */
object LayoutBuilder {
    private val NUMBER = Regex("\\d[\\d,.]*\\d|\\d")
    private val WHITESPACE = Regex("\\s+")
    private const val MAX_DATE_PIECES = 5

    fun chips(sample: String): List<Chip> {
        val out = mutableListOf<Chip>()
        for (word in sample.trim().split(WHITESPACE).filter { it.isNotEmpty() }) {
            var from = 0
            var first = true
            fun add(text: String) {
                if (text.isEmpty()) return
                out += Chip(text, first && out.isNotEmpty())
                first = false
            }
            for (number in NUMBER.findAll(word)) {
                add(word.substring(from, number.range.first))
                add(number.value)
                from = number.range.last + 1
            }
            add(word.substring(from))
        }
        return out
    }

    private fun joined(chips: List<Chip>) =
        chips.foldIndexed("") { i, acc, chip -> acc + (if (i > 0 && chip.spaceBefore) " " else "") + chip.text }

    /** The first style [text] is a date in, or null. */
    fun dateStyleFor(text: String): DateStyle? =
        DateStyle.entries.firstOrNull { MessageLayouts.readDate(text, it) != null }

    /** The first style [text] is an amount in, or null; a number with a decimal comma is the comma style. */
    fun numberStyleFor(text: String): NumberStyle? =
        NumberStyle.entries.firstOrNull { MessageLayouts.readAmount(text, it) != null }

    /**
     * A first guess, to be corrected by the person: the first number with decimals is the amount, the first run of
     * pieces that is a date is the date, any other piece holding a digit is "any text here" (an account tail or a
     * reference changes every time, and left as fixed words would stop the layout fitting the next message), and
     * the rest is fixed words.
     */
    fun suggest(chips: List<Chip>): List<Role> {
        val roles = MutableList(chips.size) { Role.TEXT }
        val decimals = Regex("[.,]\\d{1,2}$")
        val amount = chips.indices.firstOrNull {
            NUMBER.matches(chips[it].text) && decimals.containsMatchIn(chips[it].text)
        }
        amount?.let { roles[it] = Role.AMOUNT }
        run {
            for (start in chips.indices) for (size in MAX_DATE_PIECES downTo 1) {
                val end = start + size
                if (end > chips.size || (start until end).any { roles[it] != Role.TEXT }) continue
                if (dateStyleFor(joined(chips.subList(start, end))) != null) {
                    for (at in start until end) roles[at] = Role.DATE
                    return@run
                }
            }
        }
        chips.forEachIndexed { i, chip ->
            if (roles[i] == Role.TEXT && chip.text.any(Char::isDigit)) roles[i] = Role.SKIP
        }
        // A word with a digit in it ("1234-5***6789", "**6789", "12:34:56", "FT123456ABC") changes as a whole from
        // one message to the next, so all of it is one blank, unless it holds the amount or the date.
        var from = 0
        while (from < chips.size) {
            var to = from + 1
            while (to < chips.size && !chips[to].spaceBefore) to++
            val word = roles.subList(from, to)
            if (Role.SKIP in word && word.all { it == Role.TEXT || it == Role.SKIP }) word.fill(Role.SKIP)
            from = to
        }
        return roles
    }

    /** The template for [roles], or null when nothing is marked as the amount. */
    fun assemble(chips: List<Chip>, roles: List<Role>): Assembled? {
        require(chips.size == roles.size)
        val out = StringBuilder()
        var amount: String? = null
        var date: String? = null
        var i = 0
        while (i < chips.size) {
            var end = i + 1
            if (roles[i] != Role.TEXT) while (end < chips.size && roles[end] == roles[i]) end++
            val group = chips.subList(i, end)
            val space = if (i > 0 && chips[i].spaceBefore) " " else ""
            when (roles[i]) {
                Role.TEXT -> out.append(space).append(chips[i].text)
                Role.AMOUNT -> { out.append(space).append("{amount}"); amount = joined(group) }
                Role.PAYEE -> out.append(space).append("{payee}")
                Role.DATE -> { out.append(space).append("{date}"); date = joined(group) }
                Role.SKIP -> out.append(space).append("{ignore}")
            }
            i = end
        }
        return amount?.let { Assembled(out.toString(), it, date) }
    }

    /**
     * The layout for the taps, or null when it cannot be one: no amount, an amount that is not a clean number, a
     * date that is not a real date in a known style, or a template that [MessageLayouts.cleanTemplate] refuses
     * (two blanks with nothing between them).
     */
    fun layout(
        name: String,
        chips: List<Chip>,
        roles: List<Role>,
        direction: Direction,
        currency: String,
        bankAccount: String,
    ): MessageLayout? {
        val made = assemble(chips, roles) ?: return null
        val cleanName = MessageLayouts.cleanName(name) ?: return null
        val cleanCurrency = MessageLayouts.cleanCurrency(currency) ?: return null
        if (accountProblem(bankAccount)) return null
        val template = MessageLayouts.cleanTemplate(made.template) ?: return null
        val numbers = numberStyleFor(made.amountText ?: return null) ?: return null
        val dates = made.dateText?.let { dateStyleFor(it) ?: return null } ?: DateStyle.DAY_MONTH_NAME_YEAR
        return MessageLayout(cleanName, template, direction, cleanCurrency, numbers, dates, bankAccount)
    }

    /** Whether [account] is typed but is not a usable account name; blank is fine, it only means none was given. */
    fun accountProblem(account: String) = account.isNotBlank() && ShareRules.cleanAccount(account) == null

    private val BLANK = Regex("\\{(amount|payee|date|ignore)\\}")

    /**
     * The pieces of a saved [template] to edit: each blank is one piece of its own, already marked, and each word is
     * a piece of fixed words. [Chip.text] of a blank is "…", so a blank can be re-marked but never turned into words.
     */
    fun fromTemplate(template: String): Pair<List<Chip>, List<Role>> {
        val chips = mutableListOf<Chip>()
        val roles = mutableListOf<Role>()
        fun words(text: String, startsWithSpace: Boolean) {
            var space = startsWithSpace
            for (word in text.split(WHITESPACE)) {
                if (word.isEmpty()) { space = true; continue }
                chips += Chip(word, space && chips.isNotEmpty())
                roles += Role.TEXT
                space = true
            }
        }
        var from = 0
        var space = false
        for (blank in BLANK.findAll(template)) {
            val before = template.substring(from, blank.range.first)
            words(before, space)
            val gap = before.isEmpty() && space || before.lastOrNull()?.isWhitespace() == true
            chips += Chip(BLANK_TEXT, gap && chips.isNotEmpty())
            roles += when (blank.groupValues[1]) {
                "amount" -> Role.AMOUNT
                "payee" -> Role.PAYEE
                "date" -> Role.DATE
                else -> Role.SKIP
            }
            from = blank.range.last + 1
            space = false
        }
        words(template.substring(from), space)
        return chips to roles
    }

    /** What [fromTemplate] shows for a blank. */
    const val BLANK_TEXT = "…"

    /**
     * [original] with the edited pieces: the number and date styles and the enabled switch stay as they were, since
     * they belong to the messages the layout was made from. Null when the edit is not a usable layout.
     */
    fun edited(
        original: MessageLayout,
        name: String,
        chips: List<Chip>,
        roles: List<Role>,
        direction: Direction,
        currency: String,
        bankAccount: String,
    ): MessageLayout? {
        val template = assemble(chips, roles)?.template?.let { MessageLayouts.cleanTemplate(it) } ?: return null
        val cleanName = MessageLayouts.cleanName(name) ?: return null
        val cleanCurrency = MessageLayouts.cleanCurrency(currency) ?: return null
        if (accountProblem(bankAccount)) return null
        return original.copy(
            name = cleanName, template = template, direction = direction, currency = cleanCurrency,
            bankAccount = bankAccount,
        )
    }
}
