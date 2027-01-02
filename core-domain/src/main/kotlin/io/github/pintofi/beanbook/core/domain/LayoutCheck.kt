package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate

/** Why a marked part cannot be used. */
enum class Why {
    TWO_PLACES,
    NOT_READ,
    ZERO,
    NOT_REAL,
    WORDS,
    PART,
    CHOOSE,
    STOPS_EARLY,
    NO_END,
    NEW_DATE,
    TOO_LONG,
    OTHER,
}

/**
 * One thing wrong with the marks. [role] is the mark it belongs to, or null when no one row can show it; [text] is
 * the marked text, and [word] the fixed word it would stop at, for [Why.STOPS_EARLY].
 */
data class MarkProblem(val role: Role?, val why: Why, val text: String = "", val word: String = "")

/** What the marks come to: the readings when there are no [problems], and the choices the person has to make. */
data class Marks(
    val template: String?,
    val amount: BigDecimal?,
    val date: LocalDate?,
    val payee: String?,
    val numbers: NumberStyle?,
    val dates: DateStyle?,
    val numberChoices: List<NumberStyle>,
    val dateChoices: List<DateStyle>,
    val problems: List<MarkProblem>,
)

/** Judges a sample message's marks: the one place that says whether they make a layout, and if not, why. */
object LayoutCheck {
    private val AMOUNT_WORD = Regex("^(lakhs?|lacs?|crores?|million|billion)\\b", RegexOption.IGNORE_CASE)
    private val NAMED = listOf(Role.AMOUNT, Role.PAYEE, Role.DATE)

    /** The marked text of [role]: its pieces as the message has them, or null when nothing has that mark. */
    fun marked(chips: List<Chip>, roles: List<Role>, role: Role): String? {
        val mine = chips.indices.filter { roles[it] == role }
        return if (mine.isEmpty()) null else LayoutBuilder.joined(mine.map { chips[it] }).trim()
    }

    /** [text] as the amount it is in [style], for the two answers to a question. */
    fun amountIn(text: String, style: NumberStyle, currency: String): String =
        MessageLayouts.readAmount(text, style, currency)?.toPlainString().orEmpty()

    /** Whether a colon and digits follow the piece before [end], so a date marked up to there is part of a time. */
    internal fun timeFollows(chips: List<Chip>, end: Int): Boolean {
        val colon = chips.getOrNull(end) ?: return false
        if (colon.spaceBefore || !colon.text.startsWith(":")) return false
        if (colon.text.length > 1) return colon.text[1].isDigit()
        val after = chips.getOrNull(end + 1) ?: return false
        return !after.spaceBefore && after.text.firstOrNull()?.isDigit() == true
    }

    private fun runs(roles: List<Role>): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var from = 0
        while (from < roles.size) {
            var to = from
            while (to + 1 < roles.size && roles[to + 1] == roles[from]) to++
            if (roles[from] != Role.TEXT) out += from..to
            from = to + 1
        }
        return out
    }

    private class Answer<S>(val style: S?, val choices: List<S>, val problem: Why?)

    private fun amountAnswer(
        chips: List<Chip>,
        run: IntRange,
        text: String,
        currency: String,
        asked: NumberStyle?,
    ): Answer<NumberStyle> {
        val choices = MessageValues.numberChoices(text, currency)
        val next = chips.drop(run.last + 1).firstOrNull()?.text.orEmpty()
        val why = when {
            MessageValues.isZero(text) -> Why.ZERO
            choices.isEmpty() -> Why.NOT_READ
            AMOUNT_WORD.containsMatchIn(next) -> Why.WORDS
            LayoutBuilder.widen(chips, run) != run -> Why.PART
            else -> null
        }
        val style = choices.singleOrNull() ?: asked?.takeIf { it in choices }
        return Answer(style, choices, why ?: Why.CHOOSE.takeIf { style == null })
    }

    private fun dateAnswer(chips: List<Chip>, run: IntRange, text: String, asked: DateStyle?): Answer<DateStyle> {
        val time = timeFollows(chips, run.last + 1)
        val choices = if (time) emptyList() else MessageValues.dateChoices(text)
        val style = choices.singleOrNull() ?: asked?.takeIf { it in choices }
        val why = when {
            choices.isEmpty() -> if (!time && MessageValues.date(text).shaped) Why.NOT_REAL else Why.NOT_READ
            style == null -> Why.CHOOSE
            else -> null
        }
        return Answer(style, choices, why)
    }

    /**
     * Judges [roles] over [chips]. [numbers] and [dates] are the person's answers, null until given; an answer
     * counts only while it is still one of the choices. [editing] is the saved layout being changed, whose pieces
     * are blanks with no message behind them, so only the shape of the template can be judged.
     */
    fun check(
        chips: List<Chip>,
        roles: List<Role>,
        currency: String,
        numbers: NumberStyle? = null,
        dates: DateStyle? = null,
        editing: MessageLayout? = null,
    ): Marks {
        val code = MessageLayouts.cleanCurrency(currency).orEmpty()
        val runs = runs(roles)
        val problems = mutableListOf<MarkProblem>()
        NAMED.forEach { role ->
            if (runs.count { roles[it.first] == role } > 1) {
                problems += MarkProblem(role, Why.TWO_PLACES, marked(chips, roles, role).orEmpty())
            }
        }
        fun single(role: Role) = runs.singleOrNull { roles[it.first] == role }
        val amountText = marked(chips, roles, Role.AMOUNT)
        val dateText = marked(chips, roles, Role.DATE)
        var number: Answer<NumberStyle> = Answer(editing?.numbers, emptyList(), null)
        var date: Answer<DateStyle> = Answer(editing?.dates, emptyList(), null)
        if (editing == null) {
            single(Role.AMOUNT)?.let { number = amountAnswer(chips, it, amountText.orEmpty(), code, numbers) }
            single(Role.DATE)?.let { date = dateAnswer(chips, it, dateText.orEmpty(), dates) }
            number.problem?.let { problems += MarkProblem(Role.AMOUNT, it, amountText.orEmpty()) }
            date.problem?.let { problems += MarkProblem(Role.DATE, it, dateText.orEmpty()) }
        } else if (dateText != null && "{date}" !in editing.template) {
            problems += MarkProblem(Role.DATE, Why.NEW_DATE)
        }
        val made = LayoutBuilder.assemble(chips, roles)
        // Each reading stands by itself, so one part's problem does not hide what another reads.
        val amount = number.style.takeIf { number.problem == null }
            ?.let { style -> amountText?.let { MessageLayouts.readAmount(it, style, code) } }
        val day = date.style.takeIf { date.problem == null }
            ?.let { style -> dateText?.let { MessageLayouts.readDate(it, style) } }
        val payee = marked(chips, roles, Role.PAYEE)?.let { MessageLayouts.readPayee(it) }
        var template: String? = null
        if (made != null && problems.isEmpty()) {
            template = MessageLayouts.cleanTemplate(made.template)
            if (template == null) {
                problems += shapeProblem(chips, roles, made.template)
            } else if (editing == null) {
                val layout = MessageLayout(
                    "check", template, currency = code, numbers = number.style ?: NumberStyle.BY_SHAPE,
                    dates = date.style ?: DateStyle.BY_SHAPE,
                )
                val read = MessageLayouts.read(layout, LayoutBuilder.joined(chips))
                if (read != LayoutMatch(amount ?: BigDecimal.ZERO, payee, day)) {
                    problems += readProblem(chips, roles)
                }
            }
        }
        return Marks(
            template.takeIf { problems.isEmpty() }, amount, day, payee, number.style, date.style,
            number.choices, date.choices, problems,
        )
    }

    /** Why a template was refused: two blanks with nothing between them, its length, or something else. */
    private fun shapeProblem(chips: List<Chip>, roles: List<Role>, template: String): MarkProblem {
        if (template.trim().length > MessageLayouts.MAX_TEMPLATE) return MarkProblem(null, Why.TOO_LONG)
        val touching = runs(roles).zipWithNext().firstOrNull { (a, b) ->
            a.last + 1 == b.first && !chips[b.first].spaceBefore
        } ?: return MarkProblem(null, Why.OTHER)
        return endProblem(chips, roles, touching.first, Why.NO_END)
    }

    private fun endProblem(chips: List<Chip>, roles: List<Role>, run: IntRange, why: Why, word: String = "") =
        MarkProblem(
            roles[run.first].takeIf { it in NAMED }, why, LayoutBuilder.joined(chips.subList(run.first, run.last + 1)),
            word,
        )

    /** The first mark the layout cannot end where it was marked. */
    private fun readProblem(chips: List<Chip>, roles: List<Role>): MarkProblem {
        val runs = runs(roles)
        for ((index, run) in runs.withIndex()) {
            if (run.last - run.first >= 0) {
                val text = LayoutBuilder.joined(chips.subList(run.first, run.last + 1))
                if (text.length > MessageLayouts.MAX_BLANK) return MarkProblem(null, Why.TOO_LONG)
                val until = runs.getOrNull(index + 1)?.first ?: chips.size
                val between = LayoutBuilder.joined(chips.subList(run.last + 1, until))
                // Only the word right after counts: that is where the blank would stop.
                val next = between.substringBefore(' ')
                if (next.isNotEmpty() && text.contains(next, ignoreCase = true)) {
                    return endProblem(chips, roles, run, Why.STOPS_EARLY, next)
                }
                val after = runs.getOrNull(index + 1)
                val close = after != null && between.isEmpty()
                val role = roles[run.first]
                val unsure = role == Role.AMOUNT || after != null && roles[after.first] == Role.AMOUNT || ' ' in text
                if (close && unsure) return endProblem(chips, roles, run, Why.NO_END)
            }
        }
        return MarkProblem(null, Why.OTHER)
    }
}
