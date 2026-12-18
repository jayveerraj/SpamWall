package com.jayveerraj.spamwall.data

import android.content.Context
import androidx.core.content.edit
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.ScreeningSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
        }
        _state.value = new
    }

    private fun read(): ScreeningSettings {
        val defaults = ScreeningSettings()
        return ScreeningSettings(
            enabled = prefs.getBoolean(ENABLED, defaults.enabled),
            blockHidden = prefs.getBoolean(BLOCK_HIDDEN, defaults.blockHidden),
            blockUnverified = prefs.getBoolean(BLOCK_UNVERIFIED, defaults.blockUnverified),
            allowRepeated = prefs.getBoolean(ALLOW_REPEATED, defaults.allowRepeated),
            unknownCallers = prefs.getString(UNKNOWN_CALLERS, null)?.let(RuleAction::parse) ?: defaults.unknownCallers,
        )
    }

    private companion object {
        const val ENABLED = "enabled"
        const val BLOCK_HIDDEN = "block_hidden"
        const val BLOCK_UNVERIFIED = "block_unverified"
        const val ALLOW_REPEATED = "allow_repeated"
        const val UNKNOWN_CALLERS = "unknown_callers"
    }
}
