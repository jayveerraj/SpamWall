package com.jayveerraj.spamwall.data

import android.content.Context
import androidx.core.content.edit
import com.jayveerraj.spamwall.rules.QuietHours
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.ScreeningSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.DayOfWeek
import java.time.LocalTime

/** Screening switches, kept in SharedPreferences so the screening service can read them instantly. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ScreeningSettings> = _state.asStateFlow()

    @Synchronized
    fun update(transform: (ScreeningSettings) -> ScreeningSettings) {
        val new = transform(_state.value)
        prefs.edit {
            putBoolean(ENABLED, new.enabled)
            putBoolean(BLOCK_HIDDEN, new.blockHidden)
            putBoolean(BLOCK_UNVERIFIED, new.blockUnverified)
            putBoolean(ALLOW_REPEATED, new.allowRepeated)
            putString(UNKNOWN_CALLERS, new.unknownCallers.name)
            putBoolean(QUIET_SCHEDULED, new.quietHours.scheduled)
            putInt(QUIET_START, new.quietHours.start.toSecondOfDay() / 60)
            putInt(QUIET_END, new.quietHours.end.toSecondOfDay() / 60)
            putInt(QUIET_DAYS, new.quietHours.days.fold(0) { bits, day -> bits or (1 shl day.ordinal) })
            putString(QUIET_ACTION, new.quietHours.action.name)
            putBoolean(QUIET_NOW, new.quietHours.manual)
        }
        _state.value = new
    }

    private fun read(): ScreeningSettings {
        val defaults = ScreeningSettings()
        val quiet = defaults.quietHours
        fun time(key: String, default: LocalTime) =
            prefs.getInt(key, -1).takeIf { it in 0 until MINUTES_PER_DAY }?.let { LocalTime.of(it / 60, it % 60) } ?: default
        return ScreeningSettings(
            enabled = prefs.getBoolean(ENABLED, defaults.enabled),
            blockHidden = prefs.getBoolean(BLOCK_HIDDEN, defaults.blockHidden),
            blockUnverified = prefs.getBoolean(BLOCK_UNVERIFIED, defaults.blockUnverified),
            allowRepeated = prefs.getBoolean(ALLOW_REPEATED, defaults.allowRepeated),
            unknownCallers = prefs.getString(UNKNOWN_CALLERS, null)?.let(RuleAction::parse) ?: defaults.unknownCallers,
            quietHours = QuietHours(
                scheduled = prefs.getBoolean(QUIET_SCHEDULED, quiet.scheduled),
                start = time(QUIET_START, quiet.start),
                end = time(QUIET_END, quiet.end),
                days = if (prefs.contains(QUIET_DAYS)) {
                    val bits = prefs.getInt(QUIET_DAYS, 0)
                    DayOfWeek.entries.filter { bits and (1 shl it.ordinal) != 0 }.toSet()
                } else {
                    quiet.days
                },
                action = prefs.getString(QUIET_ACTION, null)?.let(RuleAction::parse) ?: quiet.action,
                manual = prefs.getBoolean(QUIET_NOW, quiet.manual),
            ),
        )
    }

    private companion object {
        const val ENABLED = "enabled"
        const val BLOCK_HIDDEN = "block_hidden"
        const val BLOCK_UNVERIFIED = "block_unverified"
        const val ALLOW_REPEATED = "allow_repeated"
        const val UNKNOWN_CALLERS = "unknown_callers"
        const val QUIET_SCHEDULED = "quiet_scheduled"
        /** Minutes after midnight. */
        const val QUIET_START = "quiet_start"
        const val QUIET_END = "quiet_end"
        /** Bit 0 is Monday. */
        const val QUIET_DAYS = "quiet_days"
        const val QUIET_ACTION = "quiet_action"
        const val QUIET_NOW = "quiet_now"
        const val MINUTES_PER_DAY = 24 * 60
    }
}
