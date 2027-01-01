package io.github.pintofi.beanbook.engine.remote

import io.github.pintofi.beanbook.core.domain.PostingDraft
import io.github.pintofi.beanbook.core.domain.TransactionDraft
import java.util.UUID

/** What a server said about itself. Unknown fields are unknown, never guessed. */
data class ServerCapabilities(
    val slug: String,
    val favaVersion: String?,
    val beancountVersion: String?,
) {
    fun describe(): String = buildString {
        append("Connected to \"").append(slug).append("\"")
        if (favaVersion != null) append(" · Fava ").append(favaVersion)
        if (beancountVersion != null) append(" · Beancount ").append(beancountVersion)
        if (favaVersion == null) {
            append(" · version unknown (this server does not report one)")
        }
    }
}

/** The outcome of submitting an entry. */
sealed interface SubmitResult {
    data class Stored(val key: String) : SubmitResult

    /** The entry was already on the server — found by its key, so nothing was sent again. */
    data class AlreadyPresent(val key: String) : SubmitResult

    data class Failed(val failure: RemoteFailure) : SubmitResult
}

/**
 * A self-hosted Fava, spoken to over HTTP or HTTPS.
 *
 * The idempotency rule is the reason this class exists rather than a handful of request
 * helpers. **Fava does not deduplicate**: two identical `PUT`s create two identical
 * transactions, and a submit that times out leaves the client genuinely unable to tell
 * whether the server got it. So every submission carries a key in its metadata, and any
 * retry asks the server whether that key is already there *before* sending anything
 * (the rule: a retried submit cannot create a duplicate entry).
 */
class FavaClient(
    private val address: RemoteAddress,
    private val transport: Transport = PlatformTransport(),
    private val credentials: BasicCredentials? = null,
) {

    /**
     * Finds the ledger slug and, if the server will say, its versions.
     *
     * The slug comes from the redirect rather than from the file name, because Fava derives
     * it from the ledger's title — guessing it breaks on every titled ledger.
     */
    fun connect(): ServerCapabilities {
        val root = transport.request(address.resolve("/"), credentials = credentials)
        val slug = slugFrom(root)
            ?: throw RemoteException(
                RemoteFailure.Unexpected(
                    "that address did not look like a Fava server (no ledger to open)",
                ),
            )

        // Best effort: the only place a version is served is the help index, as prose. A
        // server that will not say is used anyway, and said to be unknown.
        val versions = runCatching {
            val help = transport.request(
                address.resolve("/$slug/api/help?page_slug=_index"),
                credentials = credentials,
            )
            versionsFrom(help.body)
        }.getOrNull() ?: (null to null)

        return ServerCapabilities(slug, versions.first, versions.second)
    }

    /**
     * Submits [draft], exactly once.
     *
     * @param key the idempotency key. Pass the **same** key when retrying a submission whose
     *   outcome is unknown; a fresh one is a different entry.
     */
    fun submit(
        slug: String,
        draft: TransactionDraft,
        key: String = newKey(),
        checkFirst: Boolean = false,
    ): SubmitResult {
        try {
            if (checkFirst) {
                when (isPresent(slug, key)) {
                    Presence.PRESENT -> return SubmitResult.AlreadyPresent(key)
                    // Sending now could duplicate the entry, and a duplicate in someone's
                    // ledger is worse than a retry they have to press again.
                    Presence.UNKNOWN -> return SubmitResult.Failed(
                        RemoteFailure.Unexpected(
                            "the server could not say whether the entry is already there, " +
                                "so nothing was sent",
                        ),
                    )
                    Presence.ABSENT -> Unit
                }
            }

            val response = transport.request(
                url = address.resolve("/$slug/api/add_entries"),
                method = "PUT",
                credentials = credentials,
                body = entryJson(draft, key),
            )
            return if (response.isSuccess) {
                SubmitResult.Stored(key)
            } else {
                SubmitResult.Failed(RemoteFailure.Rejected(response.status, response.body))
            }
        } catch (remote: RemoteException) {
            return SubmitResult.Failed(remote.failure)
        }
    }

    /**
     * Retries a submission whose outcome is unknown.
     *
     * This is the only correct way to retry: it asks first. Calling [submit] again with a
     * fresh key after a timeout is how a duplicate is created.
     */
    fun retry(slug: String, draft: TransactionDraft, key: String): SubmitResult =
        submit(slug, draft, key, checkFirst = true)

    /** The three answers to "is it already there?" — including the honest one. */
    enum class Presence { PRESENT, ABSENT, UNKNOWN }

    /**
     * Whether an entry carrying [key] is already on the server.
     *
     * Two things here are not obvious and were both learned the hard way on a device.
     *
     * First, [refresh]: Fava answers queries from the ledger it has **in memory**, and it
     * only re-reads the file when a request makes it check. An entry written a moment ago is
     * on disk and invisible to a query until then — so the check said "not there", the retry
     * sent it again, and the ledger ended up with two.
     *
     * Second, [Presence.UNKNOWN]: a query that fails is not evidence of absence. Treating it
     * as absence is the same duplicate by another route. The same goes for a refresh that
     * fails: the query would then be answered from a ledger that may be stale, and a stale
     * "not there" is exactly the wrong answer, so the answer is [Presence.UNKNOWN] and no
     * query is made.
     */
    fun isPresent(slug: String, key: String): Presence {
        if (!refresh(slug)) return Presence.UNKNOWN
        val query = "SELECT narration WHERE any_meta('$META_KEY') = '${escape(key)}'"
        val response = try {
            transport.request(
                url = address.resolve("/$slug/api/query?query_string=" + urlEncode(query)),
                credentials = credentials,
            )
        } catch (ignored: RemoteException) {
            // Deliberately not propagated: "could not ask" is a third answer, not an error.
            // A caller that cannot reach the server must not conclude the entry is absent.
            return Presence.UNKNOWN
        }
        if (!response.isSuccess) return Presence.UNKNOWN
        // Rows are the only thing that matters, and any row means it is there.
        val rows = ROWS.find(response.body)?.groupValues?.get(1)
            ?: return Presence.UNKNOWN
        return if (rows.isNotBlank()) Presence.PRESENT else Presence.ABSENT
    }

    /**
     * Makes the server re-read its ledger if the file changed underneath it, and says whether
     * it did. A stale answer from the query is [Presence.ABSENT], and that sends the entry
     * again, so it is a duplicate and not a harmless retry: when this returns false the caller
     * must not trust a query.
     */
    private fun refresh(slug: String): Boolean = try {
        transport.request(address.resolve("/$slug/api/changed"), credentials = credentials).isSuccess
    } catch (ignored: RemoteException) {
        false
    }

    /** The JSON Fava expects, with the idempotency key carried as entry metadata. */
    internal fun entryJson(draft: TransactionDraft, key: String): String {
        val postings = draft.postings.joinToString(",") { posting ->
            // Fava reads the whole string as Beancount does, so the lot and the price go in it.
            val amount = posting.amount?.let { "${it.format()} ${afterUnits(posting)}".trim() }.orEmpty()
            val own = posting.metadata.entries.joinToString(",") { quote(it.key) + ":" + quote(it.value) }
            val postingMeta = if (own.isEmpty()) "" else ""","meta":{$own}"""
            """{"account":${quote(posting.account)},"amount":${quote(amount)}$postingMeta}"""
        }
        val meta = buildString {
            append("{").append(quote(META_KEY)).append(":").append(quote(key))
            draft.metadata.forEach { (name, value) ->
                append(",").append(quote(name)).append(":").append(quote(value))
            }
            append("}")
        }
        val tags = draft.tags.joinToString(",") { quote(it) }
        val links = draft.links.joinToString(",") { quote(it) }

        return """{"entries":[{"t":"Transaction","type":"Transaction",""" +
            """"date":${quote(draft.date)},"flag":${quote(draft.flag)},""" +
            """"payee":${quote(draft.payee.orEmpty())},"narration":${quote(draft.narration.orEmpty())},""" +
            """"meta":$meta,"tags":[$tags],"links":[$links],"postings":[$postings]}]}"""
    }

    private fun slugFrom(response: RemoteResponse): String? {
        val location = response.location ?: return null
        // "https://host/probe/income_statement/" or "/probe/income_statement/"
        var path = if ("://" in location) {
            location.substringAfter("://").substringAfter('/', "")
        } else {
            location
        }.trimStart('/')
        // A server mounted under a prefix redirects to "/fava/probe/...": the prefix is part
        // of the address already, not the slug.
        val prefix = address.basePath.trim('/')
        if (prefix.isNotEmpty() && (path == prefix || path.startsWith("$prefix/"))) {
            path = path.removePrefix(prefix).trimStart('/')
        }
        val slug = path.split('/').firstOrNull().orEmpty()
        // The slug is spliced into every later URL, and it comes from the network. Anything
        // that is not a plain path segment is treated as "not a Fava server".
        return slug.takeIf { SLUG.matches(it) && it != "." && it != ".." }
    }

    internal fun versionsFrom(body: String): Pair<String?, String?> {
        val codes = CODE.findAll(body).map { it.groupValues[1] }.toList()
        // "…Beancount version <code>3.2.3</code> and Fava <code>1.30.15</code>…"
        val beancount = codes.getOrNull(0)
        val fava = codes.getOrNull(1)
        return fava to beancount
    }

    companion object {
        /** The metadata key an idempotency token is written to. */
        const val META_KEY = "bca-id"

        fun newKey(): String = UUID.randomUUID().toString()

        /** What follows the units on a posting's line, as the draft would write it. */
        private fun afterUnits(posting: PostingDraft): String =
            posting.details?.trim()?.takeIf { it.isNotEmpty() }
                ?: listOfNotNull(posting.cost?.format(), posting.price?.let { "@ ${it.format()}" }).joinToString(" ")

        /**
         * Why [draft] cannot be saved on a server, or null when it can. Fava's add-entry call has no place for
         * comments or bare metadata values, drops quoted text after a lot's cost when it is escaped, and turns a
         * total price into a rounded per-unit one, so an entry with any of these is not sent.
         */
        fun refusal(draft: TransactionDraft): String? {
            val dropped = when {
                draft.headerComment != null || draft.notes.isNotEmpty() || draft.trailingNotes.isNotEmpty() ||
                    draft.postings.any { it.comment != null || it.notesBefore.isNotEmpty() } -> "a comment"
                draft.bareMetadata.isNotEmpty() || draft.postings.any { it.bareMetadata.isNotEmpty() } ->
                    "a number or date in metadata"
                draft.postings.any { !carries(it) } ->
                    "a total price (@@), a lot label or another lot or price form"
                else -> return null
            }
            return "Not sent: a server cannot keep $dropped. Your entry is still in the form."
        }

        private fun carries(posting: PostingDraft): Boolean {
            val rest = afterUnits(posting)
            return rest.isEmpty() || (posting.amount != null && AFTER_UNITS.matches(rest))
        }

        private const val NUMBER = """-?\d[\d,]*(?:\.\d*)?"""
        private const val MONEY = """$NUMBER\s*[A-Z][A-Z0-9'._-]*"""
        private const val DATE = """\d{4}-\d{2}-\d{2}"""
        private const val PER_UNIT = """(?:$NUMBER\s*#\s*)?$MONEY(?:\s*,\s*$DATE)?"""
        private val AFTER_UNITS = Regex(
            """(?:\{\s*(?:$PER_UNIT|$DATE)?\s*\}|\{\{\s*$MONEY(?:\s*,\s*$DATE)?\s*\}\})?""" +
                """\s*(?:@\s*$MONEY)?""",
        )

        private val SLUG = Regex("[A-Za-z0-9._~%-]+")
        private val CODE = Regex("<code>([^<]+)</code>")
        private val ROWS = Regex("\"rows\"\\s*:\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)

        private fun quote(value: String): String = buildString {
            append('"')
            value.forEach { char ->
                when (char) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (char < ' ') append("\\u%04x".format(char.code)) else append(char)
                }
            }
            append('"')
        }

        /** A key is ours and UUID-shaped, but a query string is still not a place to trust. */
        private fun escape(value: String): String = value.replace("'", "")

        private fun urlEncode(value: String): String =
            java.net.URLEncoder.encode(value, "UTF-8")
    }
}
