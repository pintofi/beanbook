package io.github.pintofi.beanbook.app.engine

import io.github.pintofi.beanbook.core.data.ShareRuleStore
import io.github.pintofi.beanbook.core.domain.ShareRule
import io.github.pintofi.beanbook.core.domain.ShareRuleSet
import io.github.pintofi.beanbook.core.domain.ShareRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The rules for shared text of the open project; read and written off the main thread, one change at a time. */
class ShareRulesState(private val store: ShareRuleStore, private val scope: CoroutineScope) {
    private val _rules = MutableStateFlow(ShareRuleSet())
    val rules: StateFlow<ShareRuleSet> = _rules.asStateFlow()

    private var projectId: String? = null
    private val changes = Mutex()

    /**
     * Read at once, on the caller's thread, like the entry-file defaults: a share lands in the form as soon as the
     * project is chosen, and must not meet the previous project's rules, or none yet.
     */
    fun open(projectId: String) {
        this.projectId = projectId
        _rules.value = store.load(projectId)
    }

    /** Adds one rule to the open project's rules, unless there is no room. */
    fun add(rule: ShareRule) {
        val now = _rules.value
        if (now.rules.size < ShareRules.MAX_RULES) replace(now.copy(rules = now.rules + rule))
    }

    /** Replaces the rules; what shows is what was kept, so a rule that is not usable disappears. */
    fun replace(set: ShareRuleSet) {
        val id = projectId ?: return
        _rules.value = set
        scope.launch {
            changes.withLock { withContext(Dispatchers.IO) { store.save(id, set) } }
            val loaded = withContext(Dispatchers.IO) { store.load(id) }
            if (projectId == id) _rules.value = loaded
        }
    }
}
