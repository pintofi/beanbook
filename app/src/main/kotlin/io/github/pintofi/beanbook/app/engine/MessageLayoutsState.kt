package io.github.pintofi.beanbook.app.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pintofi.beanbook.core.data.MessageLayoutStore
import io.github.pintofi.beanbook.core.domain.MessageLayout
import io.github.pintofi.beanbook.core.domain.MessageLayouts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The message layouts of the open project; read and written off the main thread, one change at a time. */
class MessageLayoutsState(private val store: MessageLayoutStore, private val scope: CoroutineScope) {
    private val _layouts = MutableStateFlow<List<MessageLayout>>(emptyList())
    val layouts: StateFlow<List<MessageLayout>> = _layouts.asStateFlow()

    /** The switch for all of them. */
    var enabled by mutableStateOf(true)
        private set

    /** The layouts that may read a message. */
    val active: List<MessageLayout> get() = if (enabled) _layouts.value else emptyList()

    private var projectId: String? = null
    private val changes = Mutex()

    /** Read at once, like the share rules: a share lands in the form as soon as the project is chosen. */
    fun open(projectId: String) {
        this.projectId = projectId
        _layouts.value = store.load(projectId)
        enabled = store.isEnabled(projectId)
    }

    /** Adds one layout to the open project's, unless there is no room. */
    fun add(layout: MessageLayout) {
        val now = _layouts.value
        if (now.size < MessageLayouts.MAX_LAYOUTS) replace(now + layout)
    }

    fun switchAll(on: Boolean) {
        val id = projectId ?: return
        enabled = on
        val layouts = _layouts.value
        scope.launch { changes.withLock { withContext(Dispatchers.IO) { store.save(id, layouts, on) } } }
    }

    /** Replaces the layouts; what shows is what was kept, so one that is not usable disappears. */
    fun replace(layouts: List<MessageLayout>) {
        val id = projectId ?: return
        _layouts.value = layouts
        scope.launch {
            val on = enabled
            changes.withLock { withContext(Dispatchers.IO) { store.save(id, layouts, on) } }
            val loaded = withContext(Dispatchers.IO) { store.load(id) }
            if (projectId == id) _layouts.value = loaded
        }
    }
}
