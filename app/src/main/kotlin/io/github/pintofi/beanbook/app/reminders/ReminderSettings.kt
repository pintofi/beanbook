package io.github.pintofi.beanbook.app.reminders

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pintofi.beanbook.core.domain.ReminderWindow
import java.io.File
import java.time.LocalDate

/**
 * Device-only reminder state: the hours in which a notice may be posted, and the last day one was. Plain text in
 * app-private state, outside any project, like [io.github.pintofi.beanbook.app.backup.BackupSettings]. Neither is
 * in a backup: when reminders may sound is about this phone and this person's day, and a restore or a new phone
 * must not bring a burst of notices.
 */
class ReminderSettings(private val stateDir: File) {
    private val windowFile get() = File(stateDir, "reminders-window")
    private val notifiedFile get() = File(stateDir, "reminders-notified")

    /** Observable, so the dialog that changes the hours follows the change. */
    var window: ReminderWindow by mutableStateOf(readWindow())
        private set

    private fun readWindow(): ReminderWindow {
        val parts = runCatching { windowFile.readText().trim().split(' ') }.getOrNull().orEmpty()
        val start = parts.getOrNull(0)?.toIntOrNull() ?: return ReminderWindow()
        val end = parts.getOrNull(1)?.toIntOrNull() ?: return ReminderWindow()
        return ReminderWindow.of(start, end) ?: ReminderWindow()
    }

    fun saveWindow(value: ReminderWindow) {
        stateDir.mkdirs()
        windowFile.writeText("${value.start} ${value.end}")
        window = value
    }

    /** The last day a notice was posted (or skipped because notifications are off), or null. */
    fun notifiedOn(): LocalDate? =
        runCatching { LocalDate.parse(notifiedFile.readText().trim()) }.getOrNull()

    fun recordNotified(day: LocalDate) {
        stateDir.mkdirs()
        notifiedFile.writeText(day.toString())
    }
}
