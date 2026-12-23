package io.github.pintofi.beanbook.core.domain

/**
 * What the file editor offers as the caret moves, taken from the rules of Fava's own source editor
 * (`frontend/src/codemirror/beancount-autocomplete.ts`, Fava 1.30) and read from the text of the line up to the
 * caret alone, so it needs no parse of the file.
 *
 * The same branches, in the same order: a `#` offers tags, a `^` links, a number followed by capitals a currency,
 * an indented word an account, a word at the start of a line the file-level directives, and after a date the dated
 * directives and, by directive, accounts, payees or currencies. Fava's transaction snippet is left out: the field
 * has no tab stops to walk through it.
 */
object EditorCompletion {

    enum class Kind { TAG, LINK, ACCOUNT, PAYEE, CURRENCY, DIRECTIVE, FILE_DIRECTIVE }

    /** What is being completed: its [kind], where the typed text starts, and the [typed] text up to the caret. */
    data class Context(val kind: Kind, val from: Int, val typed: String, val date: String? = null)

    /** Fava's `dated_directives`, with the transaction flags that stand in for `txn`. */
    val DATED_DIRECTIVES = listOf(
        "*", "!", "open", "close", "commodity", "balance", "pad", "note", "document", "price", "event", "query",
        "custom",
    )

    /** Fava's file-level directives. */
    val FILE_DIRECTIVES = listOf("option", "plugin", "include")

    private const val NAME = """[A-Za-z0-9\-_/.]*"""
    private const val DATE = """\d{4}-\d{2}-\d{2}"""
    // Beancount's own account rule, with its group made non-capturing so the group numbers below stand.
    private val ACCOUNT = BeancountText.ACCOUNT.pattern.replace("(", "(?:")
    private const val CCY = """[A-Z][A-Z0-9'._\-]*"""

    private val TAG = Regex("#($NAME)$")
    private val LINK = Regex("""\^($NAME)$""")
    private val NUMBER_THEN_CURRENCY = Regex("""\d[\d,.]*\s+($CCY)$""")
    private val INDENTED_WORD = Regex("""^\s+(\S+)$""")
    private val FILE_WORD = Regex("""^([a-z]+)$""")
    private val DATED = Regex("""^($DATE)\s+([a-z*!]*)$""")
    private val PAYEE = Regex("""^($DATE)\s+(?:txn|[*!&#?%A-Z])\s+"([^"]*)$""")
    private val ACCOUNT_AFTER = Regex("""^($DATE)\s+(?:open|close|balance|pad|note|document)\s+(\S*)$""")
    private val PAD_SECOND = Regex("""^($DATE)\s+pad\s+$ACCOUNT\s+(\S*)$""")
    private val OPEN_CURRENCY = Regex("""^($DATE)\s+open\s+$ACCOUNT\s+(?:\S+,)?($CCY)$""")
    private val COMMODITY_OR_PRICE = Regex("""^($DATE)\s+(?:commodity|price)\s+(\S*)$""")

    /** What the caret at [caret] in [text] is completing, or null when it is not in a place that offers anything. */
    fun at(text: String, caret: Int): Context? {
        val end = caret.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', end - 1) + 1
        val line = text.substring(lineStart, end)
        fun context(kind: Kind, match: MatchResult, group: Int = match.groupValues.size - 1, date: String? = null) =
            Context(kind, lineStart + match.groups[group]!!.range.first, match.groupValues[group], date)

        // A first string that is still open is the payee; anything else in a string is free text.
        val quotes = line.count { it == '"' }
        if (quotes % 2 == 1) {
            return PAYEE.find(line)?.let { context(Kind.PAYEE, it, 2, it.groupValues[1]) }
        }
        // A comment, and the rest of a line after it, offers nothing.
        if (stripStrings(line).contains(';')) return null

        TAG.find(line)?.let { return context(Kind.TAG, it, 1) }
        LINK.find(line)?.let { return context(Kind.LINK, it, 1) }
        NUMBER_THEN_CURRENCY.find(line)?.let { return context(Kind.CURRENCY, it, 1) }
        OPEN_CURRENCY.find(line)?.let { return context(Kind.CURRENCY, it, 2, it.groupValues[1]) }
        COMMODITY_OR_PRICE.find(line)?.let { return context(Kind.CURRENCY, it, 2, it.groupValues[1]) }
        PAD_SECOND.find(line)?.let { return context(Kind.ACCOUNT, it, 2, it.groupValues[1]) }
        ACCOUNT_AFTER.find(line)?.let { return context(Kind.ACCOUNT, it, 2, it.groupValues[1]) }
        DATED.find(line)?.let { return context(Kind.DIRECTIVE, it, 2, it.groupValues[1]) }
        INDENTED_WORD.find(line)?.let {
            val word = it.groupValues[1]
            return if (word[0].isUpperCase() || word[0].code > 127) context(Kind.ACCOUNT, it, 1) else null
        }
        FILE_WORD.find(line)?.let { return context(Kind.FILE_DIRECTIVE, it, 1) }
        return null
    }

    /** [line] with the contents of its closed strings blanked, so a `;` inside a narration is not a comment. */
    private fun stripStrings(line: String): String = line.replace(Regex(""""[^"]*""""), "\"\"")

    /**
     * The best matches for [context] among [vocabulary], at most [limit], as Fava's inputs rank them. What is
     * already typed in full is left out: there is nothing to complete.
     */
    fun suggestions(context: Context, vocabulary: LedgerVocabulary, limit: Int = 20): List<String> {
        val pool = when (context.kind) {
            Kind.TAG -> vocabulary.tags
            Kind.LINK -> vocabulary.links
            Kind.PAYEE -> vocabulary.payees
            Kind.CURRENCY -> vocabulary.currencies
            Kind.ACCOUNT -> vocabulary.accountsFor(context.date.orEmpty(), null)
            Kind.DIRECTIVE -> DATED_DIRECTIVES
            Kind.FILE_DIRECTIVE -> FILE_DIRECTIVES
        }
        return AccountSuggestions.matching(context.typed, pool).filter { it != context.typed }.take(limit)
    }

    /** What to write over the typed text for [suggestion]: directives also get the space that follows them. */
    fun insertion(context: Context, suggestion: String): String = when (context.kind) {
        Kind.DIRECTIVE, Kind.FILE_DIRECTIVE -> "$suggestion "
        else -> suggestion
    }
}
