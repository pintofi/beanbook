package io.github.pintofi.beanbook.core.domain

import java.math.BigDecimal
import java.time.LocalDate
import java.time.MonthDay

/**
 * Everything a new ledger is made from, and the text of its files.
 *
 * Pure: the same blueprint renders the same files, so a golden test can hold the output and real
 * Beancount can be asked to read it. What is written is plain Beancount with comments that say what
 * each part is for, because the file is the user's and they will open it.
 *
 * Opening-day directives (`open`, `pad`, the Fava options) are dated the day *before* [start], so
 * an opening balance is true as the books begin.
 */
data class LedgerBlueprint(
    val title: String,
    val start: LocalDate,
    val mainCurrency: String,
    /** Currencies the ledger also uses, declared as commodities. */
    val otherCurrencies: List<String> = emptyList(),
    /** Extra `operating_currency` lines, so reports can also total in these. */
    val reportCurrencies: List<String> = emptyList(),
    /** Decimal places shown per commodity. A commodity not here is left to Beancount. */
    val decimals: Map<String, Int> = emptyMap(),
    val booking: String = "STRICT",
    /** The last day of the financial year, written for Fava. 12-31 is the calendar year. */
    val fiscalYearEnd: MonthDay = MonthDay.of(12, 31),
    /** Fava's language and number format, as `language` or `language_COUNTRY` (`en`, `de_DE`). */
    val locale: String = "en",
    /** The report Fava opens on (for example `balance_sheet/`), or null for Fava's own default. */
    val defaultPage: String? = null,
    val checks: Set<Check> = DEFAULT_CHECKS,
    /** Decimal places for a commodity not in [decimals], and for the `*` precision lines. */
    val generalPlaces: Int = 2,
    /** The tolerance of the `*` line: how far an entry may be off when its amounts do not say. */
    val generalTolerance: BigDecimal = BigDecimal(DEFAULT_TOLERANCE),
    /** A tolerance chosen for a commodity; one not here gets half of its last decimal place. */
    val tolerances: Map<String, BigDecimal> = emptyMap(),
    /** What a commodity is short for (`EUR` to `€`); the code itself when missing. */
    val commodityInitials: Map<String, String> = emptyMap(),
    /** `cash`, `equity`, `bond`... for a commodity; `cash` for an ISO currency and `other` otherwise. */
    val assetClasses: Map<String, String> = emptyMap(),
    val accounts: List<AccountPlan> = STARTER_ACCOUNTS.filter { it.second }.map { it.first },
    /** Signed, in the account's currency: what each account held when the books begin. */
    val openingBalances: Map<String, Amount> = emptyMap(),
    /** Display names for commodities (`EUR` to `Euro`), passed in so the output is deterministic. */
    val commodityNames: Map<String, String> = emptyMap(),
) {

    /** Optional checks a person can switch on; each is a Beancount plugin. */
    enum class Check(val module: String, val label: String, val comment: String) {
        CHECK_COMMODITY(
            "beancount.plugins.check_commodity", "Every currency must be declared",
            "Every currency needs a commodity line in files/commodities.beancount:",
        ),
        LEAFONLY(
            "beancount.plugins.leafonly", "Post only to the last level",
            "Post only to the last level of an account, Expenses:Food:Groceries and not Expenses:Food:",
        ),
        UNIQUE_PRICES(
            "beancount.plugins.unique_prices", "No two prices for one day",
            "Two different prices for one commodity on the same day are an error:",
        ),
        SELLGAINS(
            "beancount.plugins.sellgains", "Check gains on sales",
            "A sale at a price must post its gain or loss to an Income account:",
        ),
        NOUNUSED(
            "beancount.plugins.nounused", "Every account must be used",
            "Every opened account must be used. Turn on once your accounts are in use:",
        ),
    }

    private val openingDay: LocalDate get() = start.minusDays(1)

    /** What is wrong with this blueprint, in words. Empty when it can be written. */
    fun problems(): List<String> = buildList {
        if (title.isBlank()) add("The ledger needs a name.")
        if (!CommodityName.isValid(mainCurrency)) add("\"$mainCurrency\" is not a currency code Beancount accepts.")
        (otherCurrencies + reportCurrencies).filterNot(CommodityName::isValid)
            .forEach { add("\"$it\" is not a currency code Beancount accepts.") }
        accounts.groupBy { it.name }.filterValues { it.size > 1 }.keys
            .forEach { add("$it is on the list twice.") }
        accounts.forEach { plan ->
            AccountName.problems(plan.name).forEach { add("${plan.name}: ${it.describe()}") }
            plan.currencies.filterNot(CommodityName::isValid)
                .forEach { add("${plan.name}: \"$it\" is not a currency code Beancount accepts.") }
        }
        if (!LOCALE.matches(locale)) add("\"$locale\" is not a language such as en or de_DE.")
        if (generalTolerance.signum() < 0 || tolerances.values.any { it.signum() < 0 }) {
            add("A tolerance cannot be below zero.")
        }
        if (accounts.none { it.root == AccountNames.DEFAULT.assets }) {
            add("Choose at least one Assets account. It is where your money is.")
        }
    }

    /** Relative path to file text, for every file a new ledger starts with. */
    fun render(): Map<String, String> = mapOf(
        "main.beancount" to main(),
        "files/accounts.beancount" to accountsFile(),
        "files/commodities.beancount" to commodities(),
        "files/transactions.beancount" to transactions(),
        "files/documents.beancount" to DOCUMENTS_HEADER,
    ) + priceFiles()

    /** One file of prices for each commodity but the main one, or a single placeholder when there is none. */
    private fun priceFiles(): Map<String, String> {
        val others = commodityCodes().filter { it != mainCurrency }
        if (others.isEmpty()) return mapOf("files/prices/prices.beancount" to PRICES)
        return others.associate { code ->
            "files/prices/${code.replace('\'', '_')}.beancount" to
                "; Prices of $code in $mainCurrency, one per line, for example:\n" +
                "; ${start} price $code  1.00 $mainCurrency\n"
        }
    }

    /** The accounts as written: with `Equity:Opening-Balances` accepting everything the others do. */
    fun plannedAccounts(): List<AccountPlan> {
        val others = accounts.filter { it.name != OPENING }
        val union = when {
            others.any { it.currencies.isEmpty() } -> emptyList()
            else -> others.flatMap { it.currencies }.distinct()
        }
        val equity = accounts.firstOrNull { it.name == OPENING }
            ?.copy(currencies = union)
            ?: AccountPlan(OPENING, union, locked = true, origin = AccountPlan.Origin.STARTER)
        val rounding = accounts.firstOrNull { it.name == ROUNDING }
            ?: AccountPlan(ROUNDING, locked = true, origin = AccountPlan.Origin.STARTER)
        return accounts.filter { it.name != OPENING && it.name != ROUNDING } + equity + rounding
    }

    /** Every commodity the ledger names, main currency first. */
    fun commodityCodes(): List<String> =
        (listOf(mainCurrency) + otherCurrencies + reportCurrencies + accounts.flatMap { it.currencies })
            .distinct()

    private fun main(): String = buildString {
        val name = title.replace(Regex("""[\r\n]+"""), " ").trim()
        appendLine("* $name")
        appendLine("; The top of your ledger: Beancount and Fava start reading here.")
        appendLine("; It is plain text and yours to edit. Lines starting with ; are comments,")
        appendLine("; and lines starting with * are headings.")
        appendLine()
        appendLine("option \"title\" ${BeancountText.quote(name)}")
        appendLine()
        appendLine("; Plugins run only as listed below, in that order. pad and balance come last.")
        appendLine("; https://github.com/beancount/beancount/issues/742")
        appendLine("option \"plugin_processing_mode\" \"raw\"")
        appendLine()
        appendLine("; Lets a plugin kept in this folder be loaded.")
        appendLine("option \"insert_pythonpath\" \"true\"")
        appendLine()
        appendLine("* Operating currencies")
        appendLine("; The first one is used for totals and the dashboard.")
        (listOf(mainCurrency) + reportCurrencies).distinct().forEach {
            appendLine("option \"operating_currency\" \"$it\"")
        }
        appendLine()
        appendLine("; How a sale picks the lot it comes from. STRICT asks you when it is not clear.")
        appendLine("option \"booking_method\" \"$booking\"")
        appendLine()
        precision()
        appendLine("; Receipts and statements, in one folder per account.")
        appendLine("option \"documents\" \"files/documents\"")
        appendLine()
        plugins()
        appendLine("* Fava options")
        appendLine("; Settings for the reports. Fava reads them from these dated lines; the date means nothing else.")
        defaultPage?.let {
            appendLine("; The report Fava opens on.")
            appendLine("$openingDay custom \"fava-option\" \"default-page\" \"$it\"")
        }
        appendLine("; The file Fava's editor opens first.")
        appendLine("$openingDay custom \"fava-option\" \"default-file\" \"files/transactions.beancount\"")
        appendLine("; The last day of your financial year, as month-day.")
        val day = "%02d-%02d".format(fiscalYearEnd.monthValue, fiscalYearEnd.dayOfMonth)
        appendLine("$openingDay custom \"fava-option\" \"fiscal-year-end\" \"$day\"")
        appendLine("; 0 writes amounts without lining them up in a column.")
        appendLine("$openingDay custom \"fava-option\" \"currency-column\" \"0\"")
        appendLine("$openingDay custom \"fava-option\" \"auto-reload\" \"true\"")
        appendLine("; Fava's language and number format.")
        appendLine("$openingDay custom \"fava-option\" \"locale\" ${BeancountText.quote(locale)}")
        appendLine()
        appendLine("* Includes")
        appendLine("include \"files/accounts.beancount\"")
        appendLine("include \"files/commodities.beancount\"")
        appendLine("include \"files/prices/*.beancount\"")
        appendLine("include \"files/transactions.beancount\"")
        appendLine("include \"files/documents.beancount\"")
    }

    private fun placesOf(code: String): Int = decimals[code] ?: generalPlaces

    private fun StringBuilder.precision() {
        val codes = commodityCodes().sorted()
        appendLine("** Precision")
        appendLine("; How far an entry may be off and still balance. The * line covers every other commodity.")
        appendLine("; https://beancount.github.io/docs/precision_tolerances.html")
        appendLine("option \"inferred_tolerance_default\" \"*:${generalTolerance.toPlainString()}\"")
        codes.forEach { code ->
            val value = tolerances[code]?.toPlainString() ?: tolerance(placesOf(code))
            appendLine("option \"inferred_tolerance_default\" \"$code:$value\"")
        }
        appendLine()
        appendLine("; Where tiny rounding differences are posted.")
        appendLine("option \"account_rounding\" \"$ROUNDING\"")
        appendLine()
        appendLine("; Group thousands, as in 1,234.56.")
        appendLine("option \"render_commas\" \"TRUE\"")
        appendLine()
        appendLine("; Decimal places shown. Beancount reads only the commodities named, so each has its own line.")
        appendLine("option \"display_precision\" \"*:${step(generalPlaces)}\"")
        codes.forEach { appendLine("option \"display_precision\" \"$it:${step(placesOf(it))}\"") }
        appendLine()
    }

    private fun StringBuilder.plugins() {
        appendLine("* Plugins")
        appendLine("; Turns files in the documents folder into document entries.")
        appendLine("plugin \"beancount.ops.documents\"")
        append(DEPRECIATE)
        appendLine(";plugin \"beancount.plugins.auto_accounts\"")
        check(Check.SELLGAINS)
        appendLine("; Links an entry to the receipt named in its document: line.")
        appendLine("plugin \"fava.plugins.link_documents\"")
        check(Check.LEAFONLY)
        appendLine(";plugin \"beancount.plugins.implicit_prices\"")
        check(Check.UNIQUE_PRICES)
        check(Check.NOUNUSED)
        check(Check.CHECK_COMMODITY)
        appendLine("; Every commodity line must carry these details.")
        appendLine("plugin \"beancount.plugins.commodity_attr\" \"{")
        COMMODITY_KEYS.forEach { appendLine("  '$it': None,") }
        appendLine("}\"")
        appendLine("; Fills pad entries, then checks balance lines. Keep these two last.")
        appendLine("plugin \"beancount.ops.pad\"")
        appendLine("plugin \"beancount.ops.balance\"")
        appendLine()
    }

    private fun StringBuilder.check(check: Check) {
        appendLine("; ${check.comment}")
        appendLine("${if (check in checks) "" else "; "}plugin \"${check.module}\"")
    }

    private fun commodities(): String = buildString {
        appendLine("; The commodities this ledger uses, one commodity line each.")
        appendLine("; price is the currency it is priced in; precision is the decimal places shown.")
        appendLine()
        commodityCodes().forEach { code ->
            appendLine("$openingDay commodity $code")
            appendLine("  name: ${BeancountText.quote(commodityNames[code]?.takeIf { it.isNotBlank() } ?: code)}")
            val initials = commodityInitials[code]?.takeIf { it.isNotBlank() } ?: code
            appendLine("  initials: ${BeancountText.quote(initials)}")
            appendLine("  price: ${BeancountText.quote(mainCurrency)}")
            appendLine("  asset-class: ${BeancountText.quote(assetClasses[code] ?: assetClassOf(code))}")
            appendLine("  precision: ${placesOf(code)}")
        }
    }

    private fun assetClassOf(code: String) =
        if (runCatching { java.util.Currency.getInstance(code) }.isSuccess) "cash" else "other"

    private fun accountsFile(): String = buildString {
        appendLine("; The accounts in this ledger. An account has to be opened before an entry can")
        appendLine("; use it. The currency after a name is the only one that account accepts;")
        appendLine("; leave it off to accept any. Accounts you open in Beanbook are added at the end.")
        val planned = plannedAccounts()
        val width = maxOf(MIN_NAME_WIDTH, (planned.maxOfOrNull { it.name.length } ?: 0) + 2)
        val names = AccountNames.DEFAULT
        listOf(
            names.assets to "what you own, such as cash, bank accounts and investments.",
            names.liabilities to "what you owe, such as credit cards and loans.",
            names.equity to "opening balances and the net of everything else.",
            names.income to "where money comes from, such as salary and interest.",
            names.expenses to "where money goes, such as food, rent and travel.",
        ).forEach { (root, meaning) ->
            val group = planned.filter { it.root == root }
            if (group.isNotEmpty()) {
                appendLine()
                appendLine(";; $root: $meaning")
                append(AccountPlan.openLines(group, openingDay.toString(), width))
            }
        }
    }

    private fun transactions(): String = buildString {
        appendLine("; Your transactions. Add them here, or let Beanbook write them for you.")
        val balances = openingBalances.filterKeys { name -> accounts.any { it.name == name } }
        if (balances.isNotEmpty()) {
            appendLine()
            appendLine(";; Opening balances")
            appendLine("; What each account held as these books begin. The pad line fills the account")
            appendLine("; from $OPENING, and the balance line checks the result.")
            appendLine("; To correct an opening balance, change the figure on its balance line.")
            balances.forEach { (account, amount) ->
                appendLine()
                append(DirectiveDraft.Pad(openingDay.toString(), account, OPENING).render(0))
                append(DirectiveDraft.Balance(start.toString(), account, amount).render(0))
            }
        }
    }

    private fun step(places: Int): String = BigDecimal.ONE.movePointLeft(places).toPlainString()

    /** Half the last shown place: the tolerance Beancount itself would infer for that precision. */
    private fun tolerance(places: Int): String = BigDecimal("5").movePointLeft(places + 1).toPlainString()

    companion object {
        const val OPENING = "Equity:Opening-Balances"
        const val ROUNDING = "Equity:RoundingError"
        private val LOCALE = Regex("[a-z]{2,3}(_[A-Z]{2})?")
        private val COMMODITY_KEYS = listOf("name", "initials", "price", "asset-class", "precision")

        /**
         * The checks a new ledger starts with: all but [Check.NOUNUSED], which Beancount reports as an
         * error for every account not yet used, so a ledger made with it would open full of errors.
         */
        val DEFAULT_CHECKS: Set<Check> = Check.entries.toSet() - Check.NOUNUSED

        /** The tolerance of every currency not given one of its own. */
        const val DEFAULT_TOLERANCE = "0.005"
        private const val MIN_NAME_WIDTH = 28

        private const val PRICES = "; Prices, one per line, for example:  2026-10-01 price USD  0.92 EUR\n" +
            "; Beanbook does not fetch prices. Write them here, or point a price fetcher at this file.\n"

        /** Beanbook appends the `document` entries it makes to this file. */
        private const val DOCUMENTS_HEADER = "; Documents filed under an account, written by Beanbook.\n"

        /** Not bundled with Beanbook, so written out but switched off. */
        private val DEPRECIATE = """
            |; Spreads a purchase over its useful life. Needs the beancount_interpolate package, which
            |; Beanbook does not include: install it, then remove the semicolons.
            |; plugin "beancount_interpolate.depreciate" "{
            |;     'account_income': 'Income',
            |;     'account_expenses': 'Expenses',
            |;     'account_assets': 'Assets:Non-Current',
            |;     'account_liab': 'Liabilities:Non-Current',
            |;     'aliases_after': ['deprAfter', 'depr'],
            |;     'default_duration': 'Year',
            |;     'default_step': 'Day',
            |;     'min_value': 0.05,  # cannot be smaller than 0.01
            |;     'max_new_tx': 9999,
            |;     'suffix': ' (depr %d/%d)',
            |;     'tag': 'depred'
            |; }"
            |""".trimMargin()

        /** The starter list, with the ones that are on unless somebody turns them off. */
        val STARTER_ACCOUNTS: List<Pair<AccountPlan, Boolean>> = listOf(
            starter("Assets:Cash", true),
            starter("Assets:Bank:Checking", true),
            starter("Assets:Bank:Savings", false),
            starter("Liabilities:CreditCard", false),
            starter("Income:Salary", true),
            starter("Income:Interest", false),
            starter("Expenses:Food:Groceries", true),
            starter("Expenses:Food:Restaurants", false),
            starter("Expenses:Home:Rent", true),
            starter("Expenses:Home:Utilities", false),
            starter("Expenses:Transport", true),
            starter("Expenses:Health", false),
            starter("Expenses:Shopping", false),
            starter("Expenses:Fees:Bank", false),
            AccountPlan(OPENING, locked = true, origin = AccountPlan.Origin.STARTER) to true,
        )

        private fun starter(name: String, on: Boolean) =
            AccountPlan(name, origin = AccountPlan.Origin.STARTER) to on

        /**
         * A ledger with nothing chosen: the main currency, the starter accounts that are on, and
         * books beginning on the first of [today]'s month.
         */
        fun defaults(
            title: String,
            currency: String,
            today: LocalDate,
            commodityNames: Map<String, String> = emptyMap(),
            places: Int = 2,
        ) = LedgerBlueprint(
            title = title,
            start = today.withDayOfMonth(1),
            mainCurrency = currency,
            decimals = mapOf(currency to places),
            accounts = STARTER_ACCOUNTS.filter { it.second }.map { it.first.copy(currencies = listOf(currency)) },
            commodityNames = commodityNames,
        )
    }
}
