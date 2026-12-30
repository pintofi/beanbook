package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.BeancountText
import io.github.pintofi.beanbook.core.domain.LedgerBlueprint
import java.io.File
import java.time.LocalDate

/**
 * The app-private workspace (docs/dev/storage-and-backup.md §1).
 *
 * The ledger lives here because Fava and Beancount need real POSIX paths and Android
 * hands out `content://` URIs. Runtime state — snapshots, journal, drafts, caches — is
 * kept **outside** the portable project tree so an exported project is clean.
 *
 * ```
 * <root>/projects/<id>/     canonical portable project tree
 * <root>/snapshots/<id>/    pre-write snapshots (M4)
 * <root>/journal/<id>/      write-ahead journal, one folder per write
 * <root>/drafts/<id>/       unsaved editor buffers
 * <root>/templates/<id>     named entry templates
 * <root>/share-rules/<id>    rules that suggest an account for shared text
 * <root>/message-layouts/<id> layouts that read amount, payee and date from a bank message
 * <root>/capture-inbox     bank messages read and waiting, parsed fields only, never backed up
 * <root>/cache/<id>/        parse and widget caches, never backed up
 * ```
 */
class ProjectWorkspace(private val root: File) {

    val projectsDir: File get() = root.resolve("projects")
    val snapshotsDir: File get() = root.resolve("snapshots")
    val journalDir: File get() = root.resolve("journal")
    val draftsDir: File get() = root.resolve("drafts")

    /** Changes that were undone for adding errors and are waiting for the person's answer; see [HeldWrites]. */
    val heldDir: File get() = root.resolve("held")

    /**
     * Entry templates. App state rather than ledger data: they are prefill for the entry
     * form, not directives, so they stay out of the portable tree and out of exports. A
     * backup (M9) carries them; an exported ledger folder does not.
     */
    val templatesDir: File get() = root.resolve("templates")

    /** Which file each kind of entry goes to, per project: outside the project, like [templatesDir]. */
    val entryFilesDir: File get() = root.resolve("entry-files")

    /** The rules that suggest an account for shared text, per project: outside the project, like [templatesDir]. */
    val shareRulesDir: File get() = root.resolve("share-rules")
    val messageLayoutsDir: File get() = root.resolve("message-layouts")

    /** Bank messages that were read and wait to be added, for every project at once; never backed up. */
    val captureInboxFile: File get() = root.resolve("capture-inbox")

    /** The senders whose texts are read and whether that is on, for the whole app; never backed up. */
    val smsSendersFile: File get() = root.resolve("sms-senders")

    /** The apps whose notifications are read and whether that is on, for the whole app; never backed up. */
    val notificationAppsFile: File get() = root.resolve("notification-apps")

    /** The entry being typed, per project, so a killed app does not lose it: private, and never exported. */
    val entryDraftsDir: File get() = root.resolve("entry-drafts")
    val cacheDir: File get() = root.resolve("cache")

    /**
     * Documents the person deleted, kept for a month so a delete can be taken back. Outside the
     * project tree on purpose: a deleted document is no longer part of the ledger, so it is not
     * in a backup, a mirror or an export, and nothing that reads the project sees it.
     */
    val documentTrashDir: File get() = root.resolve("document-trash")

    /** Files deleted in Files, kept for a month; outside the project tree for the same reasons. */
    val fileTrashDir: File get() = root.resolve("file-trash")

    fun projectDir(id: String): File = projectsDir.resolve(requireValidId(id))

    /** The folder of the project that holds [file], or null when it is under none. */
    fun projectHolding(file: File): File? =
        generateSequence(file.parentFile) { it.parentFile }.firstOrNull { it.parentFile == projectsDir }

    /** The root ledger file Fava is pointed at. */
    /**
     * The main ledger file of project [id]: the file the engine is pointed at and every write goes through.
     *
     * Usually `main.beancount`. A project imported from a file with another name or place keeps that name
     * and place, and says so in a record kept **outside the project** ([rootsDir]): the project folder
     * holds the person's files and nothing of the app's, or an export and the mirror would carry it. No
     * record means `main.beancount`, so projects made before records existed need no migration. This is
     * the only way to get the main file; nothing else may spell its name.
     */
    fun mainFile(id: String): File = projectDir(id).resolve(rootPath(id))

    /** Where the records of each project's main file are kept, one small file per project id. */
    val rootsDir: File get() = root.resolve("roots")

    /** The project-relative path of [id]'s main file, as recorded, or [MAIN_FILE] when nothing is. */
    fun rootPath(id: String): String = readRoot(rootRecord(id))

    /** The record file of [id]; it may not exist. */
    fun rootRecord(id: String): File = rootsDir.resolve(requireValidId(id))

    /**
     * Records that the main file of [id] is at [relative] inside the project, durably, before anything
     * depends on it. Refuses a path that is empty, absolute, holds `..` or NUL, or names no file.
     */
    fun setRoot(id: String, relative: String) {
        val clean = validRoot(relative) ?: throw IllegalArgumentException("not a path inside the project: $relative")
        require(projectDir(id).resolve(clean).isFile) { "the main file $clean is not in project $id" }
        if (clean == MAIN_FILE) {
            clearRoot(id)
            return
        }
        rootsDir.mkdirs()
        val record = rootRecord(id)
        val temporary = File(rootsDir, "${record.name}.tmp")
        Durable.writeText(temporary, clean)
        check(temporary.renameTo(record)) { "could not record the main file of $id" }
        Durable.syncDirectory(rootsDir)
    }

    /** Forgets a recorded root, so the main file is `main.beancount` again. */
    fun clearRoot(id: String) {
        rootRecord(id).delete()
    }

    fun listProjects(): List<String> =
        projectsDir.listFiles()
            // Only names that are project ids. The folder also holds what a restore, an import
            // and a project being created leave beside a project (`<id>.previous-<time>`,
            // `<id>.restoring`, `<id>.importing`, `.creating-<id>`), each with a ledger inside,
            // and none of them is a project the picker may offer or open.
            ?.filter { it.isDirectory && isValidId(it.name) && mainFile(it.name).isFile }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()

    fun exists(id: String): Boolean = mainFile(id).isFile

    /**
     * Every name in the projects folder, a project or not. A new project's id must avoid all of
     * them, not only the ones [listProjects] offers: a folder with that name and no ledger in it
     * (what a failed or interrupted import can leave) is not a project, but creating or importing
     * into its name is refused with "project already exists".
     */
    fun takenIds(): Set<String> = (listProjects() + projectsDir.list().orEmpty()).toSet()

    /**
     * Creates the starter layout described in docs/dev/storage-and-backup.md §2.
     *
     * These filenames are a convention for new projects only — imported projects keep
     * their own shape, and the app discovers structure from the root file's include graph.
     *
     * @return the main ledger file.
     */
    fun createProject(
        id: String,
        title: String = id,
        operatingCurrency: String = "USD",
        today: LocalDate = LocalDate.now(),
    ): File {
        val dir = projectDir(id)
        require(!dir.exists()) { "project already exists: $id" }
        // The currency goes into several lines of Beancount as written, so it has to be one.
        require(BeancountText.CURRENCY.matches(operatingCurrency)) {
            "not a commodity name: $operatingCurrency"
        }

        // Built beside the project and moved into place, so a crash part-way through leaves
        // nothing that looks like a project and nothing that stops the id being used again.
        // A leading dot is not a valid project id, so this name cannot be a real project's.
        val building = projectsDir.resolve("$BUILDING_PREFIX$id")
        building.deleteRecursively()
        try {
            listOf("files", "documents", "prices", "scripts", "plugins").forEach {
                building.resolve(it).mkdirs()
            }
            building.resolve(MAIN_FILE).writeText(mainTemplate(title, operatingCurrency))
            building.resolve("files/accounts.beancount")
                .writeText(accountsTemplate(today, operatingCurrency))
            building.resolve("files/transactions.beancount").writeText(TRANSACTIONS_TEMPLATE)
            building.resolve("files/commodities.beancount")
                .writeText(commoditiesTemplate(today, operatingCurrency))
            check(building.renameTo(dir)) { "could not put the new project in place: $id" }
        } catch (failure: Throwable) {
            building.deleteRecursively()
            throw failure
        }

        return mainFile(id)
    }

    /**
     * Creates a project from a [LedgerBlueprint], proves Beancount accepts it, and only then puts it in place.
     *
     * Everything is written into a staging folder beside the projects, each file flushed, and
     * [validate] is asked to read the staged ledger. If Beancount reports any error, the staging
     * folder is deleted and [BlueprintRejected] says what it found: a ledger the app generated
     * that the app's own engine will not read is the app's mistake, and nothing is left behind. When
     * the engine cannot be reached at all ([LedgerUnavailable]) the ledger is created anyway,
     * since the generator is held to real Beancount by its tests and a normal load reports
     * whatever is wrong in the usual place.
     *
     * @return the main ledger file.
     */
    suspend fun createFromBlueprint(
        id: String,
        blueprint: LedgerBlueprint,
        validate: (suspend (File) -> Result<List<String>>)? = null,
    ): File {
        val dir = projectDir(id)
        require(!dir.exists()) { "project already exists: $id" }
        val problems = blueprint.problems()
        require(problems.isEmpty()) { problems.joinToString(" ") }

        val staging = projectsDir.resolve("$BUILDING_PREFIX$id")
        staging.deleteRecursively()
        try {
            SCAFFOLD.forEach { staging.resolve(it).mkdirs() }
            blueprint.render().forEach { (path, text) ->
                val target = staging.resolve(path)
                target.parentFile?.mkdirs()
                Durable.writeText(target, text)
            }
            SCAFFOLD.forEach { Durable.syncDirectory(staging.resolve(it)) }
            Durable.syncDirectory(staging)
            validate?.invoke(staging.resolve(MAIN_FILE))?.let(::rejection)?.let { throw it }
            check(staging.renameTo(dir)) { "could not put the new project in place: $id" }
            Durable.syncDirectory(projectsDir)
        } catch (failure: Throwable) {
            staging.deleteRecursively()
            throw failure
        }
        return mainFile(id)
    }

    /**
     * What a validation outcome means for a new ledger: errors in it, or a failure that is not "the
     * engine is unavailable" (Beancount could not read it at all), are a rejection; anything else is not.
     */
    private fun rejection(outcome: Result<List<String>>): BlueprintRejected? {
        val errors = outcome.getOrNull().orEmpty()
        if (errors.isNotEmpty()) return BlueprintRejected(errors)
        return outcome.exceptionOrNull()?.takeIf { it !is LedgerUnavailable }
            ?.let { BlueprintRejected(listOf(it.message ?: "the ledger could not be read")) }
    }

    /** Deletes staging folders a crash left behind, once they are old enough not to be in use. */
    fun sweepStaleStaging(olderThanMillis: Long = STALE_STAGING_MILLIS) {
        val cutoff = System.currentTimeMillis() - olderThanMillis
        projectsDir.listFiles { f -> f.isDirectory && f.name.startsWith(BUILDING_PREFIX) }
            .orEmpty()
            .filter { it.lastModified() < cutoff }
            .forEach { it.deleteRecursively() }
    }

    /**
     * Project ids become directory names, so they are validated rather than trusted:
     * no traversal, no separators, no hidden files, no reserved names.
     */
    private fun isValidId(id: String): Boolean = runCatching { requireValidId(id) }.isSuccess

    private fun requireValidId(id: String): String {
        require(id.isNotBlank()) { "project id must not be blank" }
        require(id.length <= MAX_ID_LENGTH) { "project id too long" }
        require(id !in RESERVED_IDS) { "reserved project id: $id" }
        require(!id.startsWith(".")) { "project id must not start with a dot: $id" }
        require(id.all { it.isLetterOrDigit() || it in "-_" }) {
            "project id may only contain letters, digits, hyphen and underscore: $id"
        }
        return id
    }

    private fun mainTemplate(rawTitle: String, currency: String): String {
        // One line: it is a comment and a single option string, and a project picker that reads
        // the title line by line would otherwise find half of it.
        val title = rawTitle.replace(Regex("[\\r\\n]+"), " ").trim()
        return """
        ; $title
        ;
        ; This file is plain text and yours to edit, here or on a desktop. The app never
        ; rewrites parts of it that you did not change.

        option "title" ${BeancountText.quote(title)}
        option "operating_currency" "$currency"

        include "files/commodities.beancount"
        include "files/accounts.beancount"
        include "files/transactions.beancount"
    """.trimIndent() + "\n"
    }

    private fun accountsTemplate(today: LocalDate, currency: String): String = """
        ; Accounts must be opened before they are used.

        $today open Assets:Cash                 $currency
        $today open Assets:Bank:Checking        $currency
        $today open Expenses:Food:Groceries     $currency
        $today open Expenses:Home:Rent          $currency
        $today open Expenses:Transport          $currency
        $today open Income:Salary               $currency
        $today open Equity:Opening-Balances     $currency
    """.trimIndent() + "\n"

    private fun commoditiesTemplate(today: LocalDate, currency: String): String = """
        $today commodity $currency
    """.trimIndent() + "\n"

    companion object {
        /** The main file's name when nothing says otherwise. Spelled here and in the new-ledger blueprint only. */
        const val MAIN_FILE = "main.beancount"

        /** Whether [relative] is the main file's default, which needs no record. */
        fun isDefaultRoot(relative: String): Boolean = relative == MAIN_FILE

        /** The recorded root in [record], or [MAIN_FILE] when the file is missing or says something unusable. */
        fun readRoot(record: File): String =
            record.takeIf { it.isFile }?.let { runCatching { it.readText().trim() }.getOrNull() }
                ?.let(::validRoot) ?: MAIN_FILE

        /** [relative] as a normalised project-relative path, or null when it could leave the project. */
        fun validRoot(relative: String): String? {
            if (relative.isBlank() || '\u0000' in relative || '\\' in relative || relative.startsWith("/")) return null
            val parts = relative.split('/').filter { it.isNotEmpty() && it != "." }
            if (parts.isEmpty() || parts.any { it == ".." }) return null
            return parts.joinToString("/")
        }

        private const val MAX_ID_LENGTH = 64
        private const val BUILDING_PREFIX = ".creating-"
        private const val STALE_STAGING_MILLIS = 60L * 60 * 1000
        /** The folders of a ledger made by the setup: documents and prices live inside `files/`. */
        private val SCAFFOLD = listOf("files", "files/documents", "files/prices", "scripts", "plugins")
        private val RESERVED_IDS = setOf(".", "..")

        private val TRANSACTIONS_TEMPLATE = """
            ; Your transactions. Add them here, or let the app write them for you.
        """.trimIndent() + "\n"
    }
}

/** The ledger a blueprint made was not accepted by Beancount; [errors] is what it said. */
class BlueprintRejected(val errors: List<String>) :
    IllegalStateException("Beancount did not accept the new ledger: ${errors.take(2).joinToString("; ")}")
