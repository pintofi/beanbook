package io.github.pintofi.beanbook.core.data

import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import io.github.pintofi.beanbook.core.domain.ShareRules
import java.io.File

/**
 * The rules that suggest an account for shared text, per project: each ledger names its own accounts.
 *
 * Kept outside the project, like the entry-file defaults and the templates, because the project folder holds the
 * person's files and nothing of the app's: an export and the mirror carry no record. A backup carries it as app
 * data. One `on|off<TAB>text<TAB>account` line per rule, and an `ALL<TAB>off` line while every rule is switched
 * off. A line that is not a usable rule is skipped on reading, so a damaged file never stops the entry form.
 */
class ShareRuleStore(private val workspace: ProjectWorkspace) {

    private fun fileFor(projectId: String): File =
        workspace.shareRulesDir.resolve(workspace.projectDir(projectId).name)

    fun load(projectId: String): ShareRuleSet =
        fileFor(projectId).takeIf { it.isFile }?.let { decode(it.readText()) } ?: ShareRuleSet()

    /** Replaces the project's rules with [set]; rules that are not usable are left out, and the list is capped. */
    fun save(projectId: String, set: ShareRuleSet) {
        val clean = decode(encode(set))
        val file = fileFor(projectId)
        if (clean.rules.isEmpty() && clean.enabled) {
            file.delete()
            return
        }
        workspace.shareRulesDir.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        Durable.writeText(tmp, encode(clean))
        check(tmp.renameTo(file)) { "could not save the share rules of $projectId" }
        Durable.syncDirectory(workspace.shareRulesDir)
    }

    fun encode(set: ShareRuleSet): String =
        (if (set.enabled) "" else "ALL\toff\n") +
            set.rules.joinToString("") { "${if (it.enabled) "on" else "off"}\t${it.text}\t${it.account}\n" }

    fun decode(text: String): ShareRuleSet {
        var enabled = true
        val rules = mutableListOf<ShareRule>()
        text.lines().forEach { line ->
            val parts = line.split('\t')
            when {
                parts.size == 2 && parts[0] == "ALL" -> enabled = parts[1] != "off"
                parts.size == 3 && (parts[0] == "on" || parts[0] == "off") && rules.size < ShareRules.MAX_RULES -> {
                    val match = ShareRules.cleanText(parts[1])
                    val account = ShareRules.cleanAccount(parts[2])
                    if (match != null && account != null) rules += ShareRule(match, account, parts[0] == "on")
                }
            }
        }
        return ShareRuleSet(rules, enabled)
    }
}
