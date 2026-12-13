package io.github.pintofi.beanbook.core.data

/**
 * One entry of the diagnostics log as the screen shows it: the parts of a header line, and the lines that follow
 * it (a stack trace) folded in. [raw] is exactly the text that was read, so copying it changes nothing.
 *
 * A line that has no header of either kind is kept as an entry with no level, never dropped.
 */
data class LogLine(
    val id: Int,
    val raw: String,
    val time: String?,
    val level: LogLevel?,
    val letter: Char?,
    val tag: String?,
    val message: String,
)

private val APP_HEADER = Regex("""^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}) ([VDIWEFA])/([^:]*?): ?(.*)$""")
private val SYSTEM_HEADER = Regex("""^(\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}) ([VDIWEFA])/(.*?)\(\s*\d+\): ?(.*)$""")

private fun levelOf(letter: Char): LogLevel = when (letter) {
    'V', 'D' -> LogLevel.DEBUG
    'I' -> LogLevel.INFO
    'W' -> LogLevel.WARN
    else -> LogLevel.ERROR
}

/**
 * Groups [lines] into entries, in order. Joining every entry's [LogLine.raw] with a newline gives back
 * `lines.joinToString("\n")`, which is what lets the screen copy a line without rewriting it.
 */
fun parseLogLines(lines: List<String>): List<LogLine> {
    val out = ArrayList<LogLine>(lines.size)
    for (line in lines) {
        val match = APP_HEADER.matchEntire(line) ?: SYSTEM_HEADER.matchEntire(line)
        if (match != null) {
            val g = match.groupValues
            out += LogLine(out.size, line, g[1], levelOf(g[2][0]), g[2][0], g[3].trim(), g[4])
        } else if (out.isNotEmpty() && out.last().level != null) {
            val last = out.removeAt(out.size - 1)
            out += last.copy(raw = last.raw + "\n" + line, message = last.message + "\n" + line)
        } else {
            out += LogLine(out.size, line, null, null, null, null, line)
        }
    }
    return out
}

/** The entries with these [ids] as written, oldest first, so a copied selection reads like the log. */
fun joinSelected(lines: List<LogLine>, ids: Set<Int>): String =
    lines.filter { it.id in ids }.sortedBy { it.id }.joinToString("\n") { it.raw }

/** The ids of the rows from [a] to [b] inclusive in the order [shown] lists them, whichever comes first. */
fun idsBetween(shown: List<LogLine>, a: Int, b: Int): Set<Int> {
    val from = shown.indexOfFirst { it.id == a }
    val to = shown.indexOfFirst { it.id == b }
    if (from < 0 || to < 0) return setOfNotNull(shown.getOrNull(to)?.id)
    return shown.subList(minOf(from, to), maxOf(from, to) + 1).map { it.id }.toSet()
}
