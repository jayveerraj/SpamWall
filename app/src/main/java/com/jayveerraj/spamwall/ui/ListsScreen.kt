package com.jayveerraj.spamwall.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.data.RuleList

/** The rule list maintained in the SpamWall repository itself. */
private const val SPAMWALL_INDIA_LIST = "https://raw.githubusercontent.com/jayveerraj/SpamWall/main/lists/india.csv"

@Composable
fun ListsScreen(model: MainViewModel, modifier: Modifier = Modifier) {
    val lists by model.lists.collectAsStateWithLifecycle()
    val syncing by model.syncing.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<RuleList?>(null) }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenTitle(stringResource(R.string.lists_title), Modifier.weight(1f))
                    if (syncing) {
                        CircularProgressIndicator(Modifier.padding(end = 24.dp).size(24.dp), strokeWidth = 2.dp)
                    } else if (lists.isNotEmpty()) {
                        TextButton(onClick = model::syncNow, modifier = Modifier.padding(end = 8.dp)) {
                            Text(stringResource(R.string.lists_sync_now))
                        }
                    }
                }
                Text(
                    stringResource(R.string.lists_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (lists.none { it.url == SPAMWALL_INDIA_LIST }) {
                item(key = "addIndia") {
                    OutlinedButton(
                        onClick = { model.addList("SpamWall India", SPAMWALL_INDIA_LIST) },
                        modifier = Modifier.animateItem().padding(horizontal = 16.dp),
                    ) { Text(stringResource(R.string.lists_add_india)) }
                }
            }
            if (lists.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Filled.Share,
                        title = stringResource(R.string.lists_empty_title),
                        text = stringResource(R.string.lists_empty_text),
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            items(lists, key = { it.id }) { list ->
                ListCard(
                    list = list,
                    syncing = syncing,
                    onEnabledChange = { model.setListEnabled(list, it) },
                    onDelete = { deleting = list },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        FloatingActionButton(
            onClick = { adding = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.list_add)) }
    }

    if (adding) {
        AddListDialog(
            isUrlTaken = model::isListUrlTaken,
            onAdd = { name, url ->
                model.addList(name, url)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
    deleting?.let { list ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.list_delete_title, list.name)) },
            text = { Text(stringResource(R.string.list_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    model.deleteList(list)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ListCard(
    list: RuleList,
    syncing: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val failed = list.lastError != null
    val iconContainer by animateColorAsState(
        when {
            failed -> colors.errorContainer
            list.enabled -> colors.primaryContainer
            else -> colors.surfaceContainerHighest
        },
        label = "listIconContainer",
    )
    val iconContent by animateColorAsState(
        when {
            failed -> colors.onErrorContainer
            list.enabled -> colors.onPrimaryContainer
            else -> colors.onSurfaceVariant
        },
        label = "listIconContent",
    )
    ElevatedCard(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TintedIcon(if (failed) Icons.Filled.Warning else Icons.Filled.Share, iconContainer, iconContent)
            Column(Modifier.weight(1f)) {
                Text(list.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    list.url,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val status = when (val synced = list.lastSyncAt) {
                    null -> stringResource(R.string.list_never_synced)
                    else -> pluralStringResource(R.plurals.list_status, list.ruleCount, list.ruleCount, formatTime(synced))
                }
                Text(status, style = MaterialTheme.typography.bodyMedium)
                if (list.skippedCount > 0) {
                    Text(
                        pluralStringResource(R.plurals.list_skipped, list.skippedCount, list.skippedCount),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                list.lastError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Switch(checked = list.enabled, onCheckedChange = onEnabledChange)
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete)) }
        }
        // Only enabled lists are downloaded, so only they show progress.
        AnimatedVisibility(visible = syncing && list.enabled, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AddListDialog(isUrlTaken: suspend (String) -> Boolean, onAdd: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var taken by remember { mutableStateOf(false) }
    LaunchedEffect(url) { taken = isUrlTaken(url) }

    val urlError = when {
        url.isBlank() || url == "https://" -> null
        !url.trim().startsWith("https://", ignoreCase = true) -> stringResource(R.string.list_url_https)
        taken -> stringResource(R.string.list_url_taken)
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.list_add)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.list_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.list_url)) },
                    isError = urlError != null,
                    supportingText = { Text(urlError ?: stringResource(R.string.list_url_help)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && url.length > "https://".length && urlError == null,
                onClick = { onAdd(name, url) },
            ) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
