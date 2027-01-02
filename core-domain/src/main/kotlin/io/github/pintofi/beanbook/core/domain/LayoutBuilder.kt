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
    private val NUMBER = Regex("\\p{Nd}[\\p{Nd}.,'’]*\\p{Nd}|\\p{Nd}")
    private val WHITESPACE = Regex("[${MessageValues.SPACES}]+")
    private const val MAX_DATE_PIECES = 7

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

    internal fun joined(chips: List<Chip>) =
        chips.foldIndexed("") { i, acc, chip -> acc + (if (i > 0 && chip.spaceBefore) " " else "") + chip.text }

    private fun reads(chips: List<Chip>, range: IntRange) =
        MessageValues.amount(joined(chips.subList(range.first, range.last + 1)), NumberStyle.BY_SHAPE, "") != null ||
            MessageValues.AMBIGUOUS.matches(joined(chips.subList(range.first, range.last + 1)))

    /** [run] with the number pieces on both sides that belong to it, as in `1 234,50`. */
    internal fun widen(chips: List<Chip>, run: IntRange): IntRange {
        var from = run.first
        var to = run.last
        fun number(at: Int) = at in chips.indices && NUMBER.matches(chips[at].text)
        while (number(from - 1) && number(from) && chips[from].spaceBefore && reads(chips, from - 1..to)) from--
        while (number(to + 1) && number(to) && chips[to + 1].spaceBefore && reads(chips, from..to + 1)) to++
        return from..to
    }

    /**
     * The marks after tapping the piece at [at] with [paint] chosen. A tapped number takes the rest of a number
     * written with spaces, and punctuation between two pieces with the same mark joins them.
     */
    fun tap(chips: List<Chip>, roles: List<Role>, at: Int, paint: Role): List<Role> {
        val out = roles.toMutableList()
        if (out[at] == paint) {
            out[at] = Role.TEXT
            return out
        }
        val wide = if (paint == Role.AMOUNT && NUMBER.matches(chips[at].text)) widen(chips, at..at) else at..at
        wide.forEach { out[it] = paint }
        if (paint == Role.AMOUNT || paint == Role.PAYEE || paint == Role.DATE) {
            for (i in 1 until out.lastIndex) {
                val punctuation = chips[i].text.none(Char::isLetterOrDigit)
                if (punctuation && out[i] == Role.TEXT && out[i - 1] == paint && out[i + 1] == paint) out[i] = paint
            }
        }
        return out
    }

    /** The first run of unmarked pieces that reads as a date, one with a year before one without. */
    private fun guessedDate(chips: List<Chip>, roles: List<Role>): IntRange? {
        // A stay or a period is no one date, and neither end of it is a guess to make.
        val text = joined(chips)
        if (MessageDates.withoutRanges(text) != text) return null
        return firstDate(chips, roles, noYear = false) ?: firstDate(chips, roles, noYear = true)
    }

    private fun firstDate(chips: List<Chip>, roles: List<Role>, noYear: Boolean): IntRange? {
        for (start in chips.indices) for (size in MAX_DATE_PIECES downTo 1) {
            val end = start + size
            if (end > chips.size || (start until end).any { roles[it] != Role.TEXT }) continue
            if (isGuessableDate(chips, start, end, noYear)) return start until end
        }
        return null
    }

    private fun isGuessableDate(chips: List<Chip>, start: Int, end: Int, noYear: Boolean): Boolean {
        val text = joined(chips.subList(start, end)).trim()
        // A lone run of digits is as likely a reference as a date, and a date does not start or end on punctuation.
        val loneNumber = end - start == 1 && text.all(Char::isDigit)
        if (loneNumber || !text.first().isLetterOrDigit() || !text.last().isLetterOrDigit()) return false
        val choices = MessageValues.dateChoices(text)
        // Without a year only a named month is a guess: "12/34" is more often something else.
        val kind = choices.isNotEmpty() && choices.all { it.noYear } == noYear &&
            (!noYear || text.any(Char::isLetter))
        return kind && !LayoutCheck.timeFollows(chips, end)
    }

    /**
     * A first guess, to be corrected by the person: the first number with decimals is the amount, the first run of
     * pieces that is a date is the date, any other piece holding a digit is "any text here" (an account tail or a
     * reference changes every time, and left as fixed words would stop the layout fitting the next message), and
     * the rest is fixed words.
     */
    fun suggest(chips: List<Chip>): List<Role> {
        val roles = MutableList(chips.size) { Role.TEXT }
        val decimals = Regex("[.,]\\p{Nd}{1,2}$")
        chips.indices.firstOrNull {
            NUMBER.matches(chips[it].text) && decimals.containsMatchIn(chips[it].text) && reads(chips, it..it)
        }?.let { first -> widen(chips, first..first).forEach { roles[it] = Role.AMOUNT } }
        guessedDate(chips, roles)?.forEach { roles[it] = Role.DATE }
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
     * The layout for the taps, or null when it cannot be one: a name, currency or account that is not usable, no
     * amount, or marks that [LayoutCheck] finds a problem with. [numbers] and [dates] answer its questions.
     */
    fun layout(
        name: String,
        chips: List<Chip>,
        roles: List<Role>,
        direction: Direction,
        currency: String,
        bankAccount: String,
        numbers: NumberStyle? = null,
        dates: DateStyle? = null,
    ): MessageLayout? {
        val cleanName = MessageLayouts.cleanName(name) ?: return null
        val cleanCurrency = MessageLayouts.cleanCurrency(currency) ?: return null
        if (accountProblem(bankAccount)) return null
        val marks = LayoutCheck.check(chips, roles, cleanCurrency, numbers, dates)
        val template = marks.template ?: return null
        return MessageLayout(
            cleanName, template, direction, cleanCurrency, marks.numbers ?: return null,
            marks.dates ?: DateStyle.BY_SHAPE, bankAccount,
        )
    }

    /** The currency written beside the marked amount, or null when neither side names one. */
    fun currencyBeside(chips: List<Chip>, roles: List<Role>): String? = MessageCurrency.beside(chips, roles)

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
        val template = LayoutCheck.check(chips, roles, currency, editing = original).template ?: return null
        val cleanName = MessageLayouts.cleanName(name) ?: return null
        val cleanCurrency = MessageLayouts.cleanCurrency(currency) ?: return null
        if (accountProblem(bankAccount)) return null
        return original.copy(
            name = cleanName, template = template, direction = direction, currency = cleanCurrency,
            bankAccount = bankAccount,
        )
    }
}
