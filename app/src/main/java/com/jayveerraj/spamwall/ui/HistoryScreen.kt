package com.jayveerraj.spamwall.ui

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.data.CallEvent
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleSpec
import com.jayveerraj.spamwall.rules.Verdict
import com.jayveerraj.spamwall.rules.VerdictReason
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(model: MainViewModel, modifier: Modifier = Modifier) {
    val history by model.history.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<CallEvent?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(stringResource(R.string.history_title), Modifier.weight(1f))
                if (history.isNotEmpty()) {
                    TextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(end = 8.dp)) {
                        Text(stringResource(R.string.history_clear))
                    }
                }
            }
        }
        if (history.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Filled.Call,
                    title = stringResource(R.string.history_empty_title),
                    text = stringResource(R.string.history_empty),
                    modifier = Modifier.animateItem(),
                )
            }
        }
        items(history, key = { it.id }) { event ->
            CallEventCard(
                event,
                modifier = Modifier.animateItem().padding(horizontal = 16.dp),
                onClick = if (event.digits != null) ({ selected = event }) else null,
            )
        }
    }

    selected?.let { event -> EventDialog(event, model, onDismiss = { selected = null }) }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    model.clearHistory()
                    confirmClear = false
                }) { Text(stringResource(R.string.history_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** One screened call; shared by the history and the home screen's recent calls. */
@Composable
fun CallEventCard(event: CallEvent, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val style = actionStyle(event.action)
    ElevatedCard(modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(event.number.ifEmpty { stringResource(R.string.hidden_number) }) },
            supportingContent = {
                Column {
                    Text(verdictText(event.toVerdict()))
                    Text(
                        formatTime(event.time),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            leadingContent = { TintedIcon(style.icon, style.container, style.content) },
            trailingContent = { ActionPill(event.action) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(enabled = onClick != null) { onClick?.invoke() },
        )
    }
}

@Composable
private fun EventDialog(event: CallEvent, model: MainViewModel, onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val allowLabel = stringResource(R.string.history_allowed_label)
    val blockLabel = stringResource(R.string.history_blocked_label)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(event.number) },
        text = {
            Column {
                Text(verdictText(event.toVerdict()))
                TextButton(onClick = {
                    model.addNumberRule(event.number, RuleAction.ALLOW, allowLabel)
                    onDismiss()
                }) { Text(stringResource(R.string.history_always_allow)) }
                if (event.action != RuleAction.BLOCK) {
                    TextButton(onClick = {
                        model.addNumberRule(event.number, RuleAction.BLOCK, blockLabel)
                        onDismiss()
                    }) { Text(stringResource(R.string.history_always_block)) }
                }
                TextButton(onClick = {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(event.number, event.number))) }
                    onDismiss()
                }) { Text(stringResource(R.string.history_copy)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Rebuilds enough of the original verdict to describe it with [verdictText]. */
private fun CallEvent.toVerdict() = Verdict(
    action = action,
    reason = reason,
    rule = if (reason == VerdictReason.RULE) RuleSpec(0, ruleLabel.orEmpty(), action, ruleLabel.orEmpty(), source) else null,
)