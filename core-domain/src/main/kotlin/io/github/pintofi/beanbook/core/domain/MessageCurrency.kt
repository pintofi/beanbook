package io.github.pintofi.beanbook.core.domain

/** The currencies a bank message names, by ISO code or by a symbol that means only one of them. */
internal object MessageCurrency {
    // A fixed list: a bare three-capital word before a number ("THE 5") is not a currency, and codes that are
    // also words (TRY, ALL, TOP, CUP, PEN, COP, MAD) are left out.
    const val CODES = "AED|ARS|AUD|BDT|BGN|BHD|BRL|CAD|CHF|CLP|CNY|CZK|DKK|EGP|EUR|GBP|GHS|HKD|HUF|IDR|ILS|INR|ISK|" +
        "JOD|JPY|KES|KRW|KWD|KZT|LKR|MUR|MXN|MYR|NGN|NOK|NPR|NZD|OMR|PHP|PKR|PLN|QAR|RON|RSD|RUB|SAR|SEK|SGD|" +
        "THB|TND|TWD|TZS|UAH|UGX|USD|VND|ZAR"

    // `$`, `¥`, `kr` and `Rs` stand for several currencies and are not here.
    private val SYMBOLS = mapOf(
        "US$" to "USD", "HK$" to "HKD", "NZ$" to "NZD", "R$" to "BRL", "A$" to "AUD", "S$" to "SGD",
        "€" to "EUR", "£" to "GBP", "₹" to "INR", "₩" to "KRW", "₽" to "RUB", "₺" to "TRY", "₴" to "UAH",
        "₫" to "VND", "₪" to "ILS", "₱" to "PHP", "฿" to "THB", "₦" to "NGN", "৳" to "BDT", "₸" to "KZT",
    )

    /** A symbol as a pattern, one with letters not straight after another letter. */
    val SYMBOL = SYMBOLS.keys.joinToString("|", "(?:", ")") { symbol ->
        (if (symbol.first().isLetter()) "(?<!\\p{L})" else "") + Regex.escape(symbol)
    }

    fun ofSymbol(symbol: String): String = SYMBOLS.getValue(symbol)

    private val ENDS = Regex("(?:(?<![A-Za-z])($CODES)|($SYMBOL))$")
    private val STARTS = Regex("^(?:($CODES)(?![A-Za-z])|($SYMBOL))")

    private fun named(match: MatchResult?): String? {
        val (code, symbol) = match?.destructured ?: return null
        return code.ifEmpty { ofSymbol(symbol) }
    }

    /** The currency touching the marked amount, before it or else after it; null when neither names one. */
    fun beside(chips: List<Chip>, roles: List<Role>): String? {
        val first = roles.indexOf(Role.AMOUNT)
        if (first < 0) return null
        val before = chips.getOrNull(first - 1)?.let { named(ENDS.find(it.text)) }
        val after = chips.getOrNull(roles.lastIndexOf(Role.AMOUNT) + 1)?.let { named(STARTS.find(it.text)) }
        // "100 USD 92.50 EUR": two names that differ say nothing about the amount between them.
        return listOfNotNull(before, after).distinct().singleOrNull()
    }
}
