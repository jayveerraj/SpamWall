package com.jayveerraj.spamwall.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.data.Rule
import com.jayveerraj.spamwall.rules.NumberPattern
import com.jayveerraj.spamwall.rules.RuleAction

@Composable
fun RulesScreen(model: MainViewModel, modifier: Modifier = Modifier) {
    val rules by model.ownRules.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Rule?>(null) }
    var adding by remember { mutableStateOf(false) }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") { ScreenTitle(stringResource(R.string.rules_title)) }
            if (rules.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.AutoMirrored.Filled.List,
                        title = stringResource(R.string.rules_empty_title),
                        text = stringResource(R.string.rules_empty),
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            items(rules, key = { it.id }) { rule ->
                RuleCard(
                    rule = rule,
                    onClick = { editing = rule },
                    onEnabledChange = { model.saveRule(rule.copy(enabled = it)) },
                    modifier = Modifier.animateItem().padding(horizontal = 16.dp),
                )
            }
        }
        FloatingActionButton(
            onClick = { adding = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.rule_add)) }
    }

    if (adding || editing != null) {
        RuleDialog(
            initial = editing,
            onSave = {
                model.saveRule(it)
                adding = false
                editing = null
            },
            onDelete = editing?.let { rule ->
                {
                    model.deleteRule(rule)
                    editing = null
                }
            },
            onDismiss = {
                adding = false
                editing = null
            },
        )
    }
}

@Composable
private fun RuleCard(rule: Rule, onClick: () -> Unit, onEnabledChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val style = actionStyle(rule.action)
    val colors = MaterialTheme.colorScheme
    val iconContainer by animateColorAsState(if (rule.enabled) style.container else colors.surfaceContainerHighest, label = "ruleIconContainer")
    val iconContent by animateColorAsState(if (rule.enabled) style.content else colors.onSurfaceVariant, label = "ruleIconContent")
    ElevatedCard(modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(rule.label.ifBlank { rule.pattern }) },
            supportingContent = {
                val pattern = if (rule.label.isBlank()) "" else "${rule.pattern} · "
                Text(pattern + actionLabel(rule.action))
            },
            leadingContent = { TintedIcon(style.icon, iconContainer, iconContent) },
            trailingContent = { Switch(checked = rule.enabled, onCheckedChange = onEnabledChange) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClick),
        )
    }
}

@Composable
private fun RuleDialog(initial: Rule?, onSave: (Rule) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var pattern by remember { mutableStateOf(initial?.pattern.orEmpty()) }
    var action by remember { mutableStateOf(initial?.action ?: RuleAction.BLOCK) }
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    val error = remember(pattern) {
        if (pattern.isBlank()) null else runCatching { NumberPattern.parse(pattern) }.exceptionOrNull()?.message
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.rule_add else R.string.rule_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text(stringResource(R.string.rule_pattern)) },
                    isError = error != null,
                    supportingText = { Text(error ?: stringResource(R.string.rule_pattern_help)) },
                    // Not the phone keypad: regex rules need '/', '\' and letters.
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    RuleAction.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = action == option,
                            onClick = { action = option },
                            shape = SegmentedButtonDefaults.itemShape(index, RuleAction.entries.size),
                        ) { Text(actionLabel(option)) }
                    }
                }
                Text(
                    stringResource(
                        when (action) {
                            RuleAction.BLOCK -> R.string.action_block_help
                            RuleAction.SILENCE -> R.string.action_silence_help
                            RuleAction.ALLOW -> R.string.action_allow_help
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.rule_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = pattern.isNotBlank() && error == null,
                onClick = {
                    val base = initial ?: Rule(pattern = "", action = action)
                    onSave(base.copy(pattern = pattern.trim(), action = action, label = label.trim()))
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            if (onDelete != null) {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
