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
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.jayveerraj.spamwall.data.ScreeningEvent
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.IndianSender
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleSpec
import com.jayveerraj.spamwall.rules.Verdict
import com.jayveerraj.spamwall.rules.VerdictReason
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(model: MainViewModel, modifier: Modifier = Modifier) {
    val history by model.history.collectAsStateWithLifecycle()
    val appLabels by model.appLabels.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<ScreeningEvent?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<Channel?>(null) }
    // Filtering only helps once there are both calls and messages.
    val mixed = remember(history) { history.map { it.channel }.distinct().size > 1 }
    val shown = remember(history, filter, mixed) {
        val channel = filter.takeIf { mixed }
        if (channel == null) history else history.filter { it.channel == channel }
    }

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
        if (mixed) {
            item(key = "filter") {
                Row(
                    Modifier.animateItem().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(null, Channel.CALL, Channel.MESSAGE).forEach { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = {
                                Text(
                                    stringResource(
                                        when (option) {
                                            null -> R.string.history_filter_all
                                            Channel.CALL -> R.string.scope_calls
                                            Channel.MESSAGE -> R.string.scope_messages
                                        }
                                    )
                                )
                            },
                        )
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
        items(shown, key = { it.id }) { event ->
            ScreeningEventCard(
                event,
                appLabels,
                modifier = Modifier.animateItem().padding(horizontal = 16.dp),
                onClick = if (event.canMakeRule) ({ selected = event }) else null,
            )
        }
    }

    selected?.let { event -> EventDialog(event, appLabels, model, onDismiss = { selected = null }) }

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

/** One screened call or message; shared by the history and the home screen's recent list. */
@Composable
fun ScreeningEventCard(
    event: ScreeningEvent,
    appLabels: Map<String, String>,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val style = actionStyle(event.action)
    ElevatedCard(modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(event.number.ifEmpty { stringResource(R.string.hidden_number) }) },
            supportingContent = {
                Column {
                    Text(verdictText(event.toVerdict(), event.reporter?.let { appLabels[it] ?: it }))
                    Text(
                        eventDetails(event, appLabels),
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

/** "Message · via Messages · 12 Dec, 10:30": what it was, which connected app screened it, and when. */
@Composable
private fun eventDetails(event: ScreeningEvent, appLabels: Map<String, String>): String {
    val channel = stringResource(if (event.channel == Channel.MESSAGE) R.string.channel_message else R.string.channel_call)
    // A reported event already names its app in the verdict.
    val via = event.reporter
        ?.takeIf { event.reason != VerdictReason.REPORTED }
        ?.let { stringResource(R.string.history_via, appLabels[it] ?: it) }
    return listOfNotNull(channel, via, formatTime(event.time)).joinToString(" · ")
}

/** True when the event names a number or sender a rule can be made for. */
private val ScreeningEvent.canMakeRule: Boolean get() = digits != null || (channel == Channel.MESSAGE && number.isNotEmpty())

private val ScreeningEvent.isSenderName: Boolean get() = digits == null && channel == Channel.MESSAGE

@Composable
private fun EventDialog(event: ScreeningEvent, appLabels: Map<String, String>, model: MainViewModel, onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val allowLabel = stringResource(R.string.history_allowed_label)
    val blockLabel = stringResource(R.string.history_blocked_label)
    val sender = event.isSenderName
    // Indian business names: the rule covers the business through any operator, so say which business and type.
    val indian = remember(event) { if (sender) IndianSender.parse(event.number) else null }

    @Composable
    fun ruleText(action: RuleAction): String {
        val allow = action == RuleAction.ALLOW
        return when {
            indian?.type != null -> stringResource(
                if (allow) R.string.history_always_allow_header_type else R.string.history_always_block_header_type,
                messageTypeLabel(indian.type).inSentence(),
                indian.header,
            )
            indian != null -> stringResource(
                if (allow) R.string.history_always_allow_header else R.string.history_always_block_header,
                indian.header,
            )
            sender -> stringResource(if (allow) R.string.history_always_allow_sender else R.string.history_always_block_sender)
            else -> stringResource(if (allow) R.string.history_always_allow else R.string.history_always_block)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(event.number) },
        text = {
            Column {
                Text(verdictText(event.toVerdict(), event.reporter?.let { appLabels[it] ?: it }))
                TextButton(onClick = {
                    model.addRuleFor(event, RuleAction.ALLOW, allowLabel)
                    onDismiss()
                }) { Text(ruleText(RuleAction.ALLOW)) }
                if (event.action != RuleAction.BLOCK) {
                    TextButton(onClick = {
                        model.addRuleFor(event, RuleAction.BLOCK, blockLabel)
                        onDismiss()
                    }) { Text(ruleText(RuleAction.BLOCK)) }
                }
                TextButton(onClick = {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(event.number, event.number))) }
                    onDismiss()
                }) { Text(stringResource(if (sender) R.string.history_copy_sender else R.string.history_copy)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Rebuilds enough of the original verdict to describe it with [verdictText]. */
private fun ScreeningEvent.toVerdict() = Verdict(
    action = action,
    reason = reason,
    rule = if (reason == VerdictReason.RULE || reason == VerdictReason.REPORTED) {
        RuleSpec(0, ruleLabel.orEmpty(), action, ruleLabel.orEmpty(), source)
    } else {
        null
    },
)