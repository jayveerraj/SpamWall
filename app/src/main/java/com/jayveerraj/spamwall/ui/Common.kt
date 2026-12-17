package com.jayveerraj.spamwall.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleSpec
import com.jayveerraj.spamwall.rules.Verdict
import com.jayveerraj.spamwall.rules.VerdictReason

@Composable
fun actionLabel(action: RuleAction): String = stringResource(
    when (action) {
        RuleAction.BLOCK -> R.string.action_block
        RuleAction.SILENCE -> R.string.action_silence
        RuleAction.ALLOW -> R.string.action_allow
    }
)

@Composable
private fun ruleName(rule: RuleSpec): String {
    val name = rule.label.ifBlank { rule.pattern }
    return rule.source?.let { stringResource(R.string.rule_from_list, name, it) } ?: name
}

/** One sentence explaining what SpamWall does (or did) with a call. */
@Composable
fun verdictText(verdict: Verdict): String = when (verdict.reason) {
    VerdictReason.DISABLED -> stringResource(R.string.verdict_disabled)
    VerdictReason.NO_MATCH -> stringResource(R.string.verdict_no_match)
    VerdictReason.HIDDEN -> stringResource(R.string.verdict_hidden)
    VerdictReason.UNVERIFIED -> stringResource(R.string.verdict_unverified)
    VerdictReason.REPEATED -> stringResource(R.string.verdict_repeated)
    VerdictReason.RULE -> {
        val name = verdict.rule?.let { ruleName(it) }.orEmpty()
        stringResource(
            when (verdict.action) {
                RuleAction.BLOCK -> R.string.verdict_blocked_by
                RuleAction.SILENCE -> R.string.verdict_silenced_by
                RuleAction.ALLOW -> R.string.verdict_allowed_by
            },
            name,
        )
    }
}

@Composable
fun formatTime(time: Long): String = DateUtils.formatDateTime(
    LocalContext.current,
    time,
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
)

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = modifier.padding(horizontal = 16.dp, vertical = 16.dp))
}
