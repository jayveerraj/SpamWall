package com.jayveerraj.spamwall.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.data.Rule
import com.jayveerraj.spamwall.rules.Countries
import com.jayveerraj.spamwall.rules.Country
import com.jayveerraj.spamwall.rules.DraftProblem
import com.jayveerraj.spamwall.rules.IndianSender
import com.jayveerraj.spamwall.rules.MessageType
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleDraft
import com.jayveerraj.spamwall.rules.RuleKind
import com.jayveerraj.spamwall.rules.RulePattern
import com.jayveerraj.spamwall.rules.RuleScope
import com.jayveerraj.spamwall.rules.SenderId
import com.jayveerraj.spamwall.rules.SenderPattern
import java.util.Locale

@Composable
fun RulesScreen(model: MainViewModel, modifier: Modifier = Modifier) {
    val rules by model.ownRules.collectAsStateWithLifecycle()
    val appLabels by model.appLabels.collectAsStateWithLifecycle()
    val connectedApps by model.connectedApps.collectAsStateWithLifecycle()
    val tipDismissed by model.promotionsTipDismissed.collectAsStateWithLifecycle()
    val homeIso = remember { model.homeCountryIso() }
    var editing by remember { mutableStateOf<Rule?>(null) }
    var adding by remember { mutableStateOf(false) }
    val noApps = connectedApps.isEmpty()
    // Rules for both calls and messages are mostly about calls, so only messages-only rules count.
    val waitingForApp = noApps && rules.any { it.enabled && it.scope == RuleScope.MESSAGES }
    val showPromotionsTip = !tipDismissed && homeIso.equals(RuleDraft.INDIA, ignoreCase = true) &&
        rules.none { SenderId.normalize(it.pattern) in PROMOTION_PATTERNS }
    val promotionsLabel = stringResource(R.string.rules_tip_promotions_label)

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") { ScreenTitle(stringResource(R.string.rules_title)) }
            if (waitingForApp) {
                item(key = "waiting") { MessagesWaitingBanner(Modifier.animateItem().padding(horizontal = 16.dp)) }
            }
            if (showPromotionsTip) {
                item(key = "promotions") {
                    PromotionsTip(
                        onAdd = { model.blockPromotions(promotionsLabel) },
                        onDismiss = model::dismissPromotionsTip,
                        modifier = Modifier.animateItem().padding(horizontal = 16.dp),
                    )
                }
            }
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
                    homeIso = homeIso,
                    addedBy = rule.addedBy?.let { appLabels[it] ?: it },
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
            homeIso = homeIso,
            messagesNeedApp = noApps,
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
private fun RuleCard(
    rule: Rule,
    homeIso: String?,
    addedBy: String?,
    onClick: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = actionStyle(rule.action)
    val colors = MaterialTheme.colorScheme
    val iconContainer by animateColorAsState(if (rule.enabled) style.container else colors.surfaceContainerHighest, label = "ruleIconContainer")
    val iconContent by animateColorAsState(if (rule.enabled) style.content else colors.onSurfaceVariant, label = "ruleIconContent")
    val summary = ruleSummary(rule.pattern, homeIso)
    val scope = when (rule.scope) {
        RuleScope.BOTH -> null
        RuleScope.CALLS -> stringResource(R.string.rule_scope_calls_only)
        // Sender names only ever match messages, so saying it adds nothing.
        RuleScope.MESSAGES -> stringResource(R.string.rule_scope_messages_only).takeUnless { SenderPattern.isSenderPattern(rule.pattern) }
    }
    val author = addedBy?.let { stringResource(R.string.rule_added_by, it) }
    ElevatedCard(modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(rule.label.ifBlank { summary }) },
            supportingContent = {
                val what = summary.takeIf { rule.label.isNotBlank() }
                Text(listOfNotNull(what, actionLabel(rule.action), scope, author).joinToString(" · "))
            },
            leadingContent = { TintedIcon(style.icon, iconContainer, iconContent) },
            trailingContent = { Switch(checked = rule.enabled, onCheckedChange = onEnabledChange) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClick),
        )
    }
}

/** Rules that already block or silence every promotional message, normalized with [SenderId.normalize]. */
private val PROMOTION_PATTERNS = setOf(MainViewModel.PROMOTIONS_PATTERN, "sender:*-P").map(SenderId::normalize).toSet()

/** Shown in India until the user blocks promotional messages or says "Not now". */
@Composable
private fun PromotionsTip(onAdd: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.rules_tip_promotions_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.rules_tip_promotions_text),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp, end = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.not_now)) }
                TextButton(onClick = onAdd) { Text(stringResource(R.string.rule_add)) }
            }
        }
    }
}

/** Explains why message rules do nothing yet: SpamWall never sees SMS without a connected messaging app. */
@Composable
private fun MessagesWaitingBanner(modifier: Modifier = Modifier) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TintedIcon(
                Icons.Filled.Info,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Column {
                Text(stringResource(R.string.rules_messages_waiting_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.rules_messages_waiting_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** A rule's pattern in words, e.g. "Starts with +91 140"; patterns the editor can't express are shown as written. */
@Composable
private fun ruleSummary(pattern: String, homeIso: String?): String {
    val draft = remember(pattern, homeIso) { RuleDraft.fromPattern(pattern, homeIso) }
    val shown = draft.shown() ?: return pattern
    return when (draft.kind) {
        RuleKind.NUMBER -> shown
        RuleKind.STARTS_WITH -> stringResource(R.string.rule_summary_starts, shown)
        RuleKind.ENDS_WITH -> stringResource(R.string.rule_summary_ends, shown)
        RuleKind.CONTAINS -> stringResource(R.string.rule_summary_contains, shown)
        RuleKind.COUNTRY -> draft.country!!.let { stringResource(R.string.rule_summary_country, countryNames(it), it.code) }
        RuleKind.SENDER -> {
            val type = draft.messageType
            when {
                !draft.isIndianSender -> stringResource(R.string.rule_summary_sender, shown)
                type == null -> stringResource(R.string.rule_summary_sender_in, shown)
                shown.isEmpty() -> stringResource(R.string.rule_summary_sender_in_all, messageTypeLabel(type).inSentence())
                else -> stringResource(R.string.rule_summary_sender_in_type, messageTypeLabel(type), shown)
            }
        }
        RuleKind.ADVANCED -> pattern
    }
}

/** Example sender names a draft for [header] matches, through two operators: "AD-HDFCBK-S, VM-HDFCBK-P". */
private fun exampleSenders(header: String, type: MessageType?): String =
    listOf("AD" to (type ?: MessageType.SERVICE), "VM" to (type ?: MessageType.PROMOTIONAL))
        .joinToString(", ") { (operator, shownType) -> "$operator-$header-${shownType.suffix}" }

/** The country's name, followed by those sharing its calling code: "Russia, Kazakhstan". */
private fun countryNames(country: Country): String =
    (listOf(country) + Countries.sharingCode(country)).joinToString(", ") { countryName(it) }

private fun countryName(country: Country): String = Locale.Builder().setRegion(country.iso).build().displayCountry

private fun flag(iso: String): String = iso.uppercase(Locale.ROOT).map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

private fun countryLabel(country: Country): String = "${flag(country.iso)} ${countryName(country)} (+${country.code})"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDialog(
    initial: Rule?,
    homeIso: String?,
    messagesNeedApp: Boolean,
    onSave: (Rule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val home = remember(homeIso) { Countries.byIso(homeIso) }
    val start = remember { initial?.let { RuleDraft.fromPattern(it.pattern, homeIso) } ?: RuleDraft(RuleKind.NUMBER, home) }
    val startsAdvanced = start.kind == RuleKind.ADVANCED
    val startsSender = start.kind == RuleKind.SENDER
    var kind by remember { mutableStateOf(start.kind) }
    var country by remember { mutableStateOf(start.country ?: home) }
    var digits by remember { mutableStateOf(if (startsAdvanced || startsSender) "" else start.input) }
    var sender by remember { mutableStateOf(if (startsSender) start.input else "") }
    // Decides how sender names are read: Indian business names match through any operator.
    val senderCountry = remember { if (startsSender) start.country else home }
    var messageType by remember { mutableStateOf(start.messageType) }
    var advanced by remember { mutableStateOf(if (startsAdvanced) start.input else "") }
    var action by remember { mutableStateOf(initial?.action ?: RuleAction.BLOCK) }
    var scope by remember { mutableStateOf(initial?.scope ?: RuleScope.BOTH) }
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }

    val isSender = kind == RuleKind.SENDER
    val draft = RuleDraft(
        kind = kind,
        country = if (isSender) senderCountry else country,
        input = when (kind) {
            RuleKind.ADVANCED -> advanced
            RuleKind.SENDER -> sender
            RuleKind.COUNTRY -> ""
            else -> digits
        },
        messageType = if (isSender) messageType else null,
    )
    val unchanged = remember { draft }
    val problem = draft.problem
    val advancedError = remember(advanced) {
        if (advanced.isBlank()) null else runCatching { RulePattern.parse(advanced) }.exceptionOrNull()?.message
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.rule_add else R.string.rule_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.rule_kind_title), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    RuleKind.entries.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = {
                                if (option == RuleKind.ADVANCED && advanced.isBlank()) advanced = draft.toPattern().orEmpty()
                                kind = option
                            },
                            label = { Text(kindLabel(option)) },
                        )
                    }
                }

                if (draft.usesCountry) {
                    CountryField(
                        country = country,
                        home = home,
                        onChange = { country = it },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
                if (draft.usesDigits) {
                    OutlinedTextField(
                        value = digits,
                        onValueChange = { digits = it },
                        label = { Text(digitsLabel(kind)) },
                        isError = problem == DraftProblem.NOT_DIGITS,
                        supportingText = {
                            Text(
                                if (problem == DraftProblem.NOT_DIGITS) stringResource(R.string.rule_problem_not_digits)
                                else digitsHelp(kind)
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (kind == RuleKind.SENDER) {
                    val indian = draft.isIndianSender
                    OutlinedTextField(
                        value = sender,
                        onValueChange = {
                            sender = it
                            // A whole name like AD-HDFCBK-P also says which type of message it is.
                            if (indian) IndianSender.parseTyped(it)?.type?.let { typed -> messageType = typed }
                        },
                        label = { Text(stringResource(R.string.rule_sender)) },
                        isError = problem == DraftProblem.NOT_A_NAME || problem == DraftProblem.NOT_A_HEADER,
                        supportingText = {
                            Text(
                                stringResource(
                                    when {
                                        problem == DraftProblem.NOT_A_NAME -> R.string.rule_problem_not_a_name
                                        problem == DraftProblem.NOT_A_HEADER -> R.string.rule_problem_not_a_header
                                        indian -> R.string.rule_sender_help_in
                                        else -> R.string.rule_sender_help
                                    }
                                )
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            capitalization = KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (indian) {
                        Text(
                            stringResource(R.string.rule_message_type_title),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            (listOf(null) + MessageType.entries).forEach { option ->
                                FilterChip(
                                    selected = messageType == option,
                                    onClick = { messageType = option },
                                    label = { Text(messageTypeLabel(option)) },
                                )
                            }
                        }
                        Text(
                            messageTypeHelp(messageType),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
                if (kind == RuleKind.ADVANCED) {
                    OutlinedTextField(
                        value = advanced,
                        onValueChange = { advanced = it },
                        label = { Text(stringResource(R.string.rule_pattern)) },
                        isError = advancedError != null,
                        supportingText = { Text(advancedError ?: stringResource(R.string.rule_pattern_help)) },
                        // Not the phone keypad: regex rules need '/', '\' and letters.
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (problem == null) {
                    RulePreview(draft, home, action)
                }

                // Sender names only ever match messages.
                if (kind != RuleKind.SENDER) {
                    Text(
                        stringResource(R.string.rule_scope_title),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        RuleScope.entries.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = scope == option,
                                onClick = { scope = option },
                                shape = SegmentedButtonDefaults.itemShape(index, RuleScope.entries.size),
                            ) { Text(scopeLabel(option)) }
                        }
                    }
                }
                if (messagesNeedApp && (isSender || scope == RuleScope.MESSAGES)) {
                    Text(
                        stringResource(R.string.rule_messages_need_app),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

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
                enabled = problem == null,
                onClick = {
                    // Untouched rules keep their pattern exactly as written, even if the editor would format it differently.
                    val pattern = if (initial != null && draft == unchanged) initial.pattern else draft.toPattern() ?: return@TextButton
                    val base = initial ?: Rule(pattern = "", action = action)
                    val savedScope = if (kind == RuleKind.SENDER) RuleScope.MESSAGES else scope
                    onSave(base.copy(pattern = pattern.trim(), action = action, label = label.trim(), scope = savedScope))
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

/** What the rule will match, in a sentence, plus a warning when it is broader than people may expect. */
@Composable
private fun RulePreview(draft: RuleDraft, home: Country?, action: RuleAction) {
    val shown = draft.shown() ?: return
    val text = when (draft.kind) {
        RuleKind.NUMBER -> stringResource(R.string.rule_preview_number, shown)
        RuleKind.STARTS_WITH -> stringResource(R.string.rule_preview_starts, shown)
        RuleKind.ENDS_WITH -> stringResource(R.string.rule_preview_ends, shown)
        RuleKind.CONTAINS -> stringResource(R.string.rule_preview_contains, shown)
        RuleKind.COUNTRY -> draft.country!!.let { stringResource(R.string.rule_preview_country, countryNames(it), it.code) }
        RuleKind.SENDER -> {
            val type = draft.messageType
            when {
                !draft.isIndianSender -> stringResource(R.string.rule_preview_sender, shown)
                type == null -> stringResource(R.string.rule_preview_sender_in, shown, exampleSenders(shown, null))
                shown.isEmpty() -> stringResource(R.string.rule_preview_sender_in_all, messageTypeLabel(type).inSentence())
                else -> stringResource(R.string.rule_preview_sender_in_type, shown, messageTypeLabel(type).inSentence(), exampleSenders(shown, type))
            }
        }
        RuleKind.ADVANCED -> return
    }
    val restrictive = action != RuleAction.ALLOW
    val warning = when {
        !restrictive -> null
        draft.kind == RuleKind.COUNTRY && home != null && draft.country?.code == home.code -> stringResource(R.string.rule_warning_home)
        (draft.kind == RuleKind.ENDS_WITH || draft.kind == RuleKind.CONTAINS) && shown.length < MIN_LOOSE_DIGITS ->
            stringResource(R.string.rule_warning_few_digits)
        // Every promotional message is exactly what people expect; every service or bank message is not.
        draft.isIndianSender && shown.isEmpty() ->
            if (draft.messageType == MessageType.PROMOTIONAL) null else stringResource(R.string.rule_warning_sender_type_all)
        draft.kind == RuleKind.SENDER && shown.count { it != '*' && it != '?' } < MIN_SENDER_CHARACTERS ->
            stringResource(R.string.rule_warning_sender_broad)
        else -> null
    }
    Surface(
        color = if (warning == null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (warning != null) {
                Text(warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Fewer digits than this at the end of or anywhere in a number match a large share of all calls. */
private const val MIN_LOOSE_DIGITS = 3

/** A sender pattern with fewer fixed characters than this (like `*-P` or `*`) matches many senders. */
private const val MIN_SENDER_CHARACTERS = 3

@Composable
private fun scopeLabel(scope: RuleScope): String = stringResource(
    when (scope) {
        RuleScope.BOTH -> R.string.scope_both
        RuleScope.CALLS -> R.string.scope_calls
        RuleScope.MESSAGES -> R.string.scope_messages
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountryField(country: Country?, home: Country?, onChange: (Country) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val choices = remember(home) {
        val sorted = Countries.all.map { it to countryLabel(it) }.sortedBy { countryName(it.first) }
        // The phone's own country first: it is the one people pick most.
        sorted.sortedByDescending { it.first == home }
    }
    val matches = remember(query, choices) {
        val text = query.trim()
        val code = text.trimStart('+')
        if (text.isEmpty()) choices
        else choices.filter { (c, _) -> countryName(c).contains(text, ignoreCase = true) || (code.isNotEmpty() && c.code.startsWith(code)) }
    }
    fun close() {
        expanded = false
        query = ""
    }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (it) expanded = true else close() }, modifier = modifier) {
        OutlinedTextField(
            value = if (expanded) query else country?.let(::countryLabel).orEmpty(),
            onValueChange = {
                query = it
                expanded = true
            },
            label = { Text(stringResource(R.string.rule_country)) },
            placeholder = { Text(stringResource(R.string.rule_country_search)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = ::close) {
            matches.forEach { (c, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onChange(c)
                        close()
                    },
                )
            }
        }
    }
}

@Composable
private fun messageTypeHelp(type: MessageType?): String = stringResource(
    when (type) {
        null -> R.string.message_type_any_help
        MessageType.PROMOTIONAL -> R.string.message_type_promotional_help
        MessageType.SERVICE -> R.string.message_type_service_help
        MessageType.TRANSACTIONAL -> R.string.message_type_transactional_help
        MessageType.GOVERNMENT -> R.string.message_type_government_help
    }
)

@Composable
private fun kindLabel(kind: RuleKind): String = stringResource(
    when (kind) {
        RuleKind.NUMBER -> R.string.rule_kind_number
        RuleKind.STARTS_WITH -> R.string.rule_kind_starts
        RuleKind.ENDS_WITH -> R.string.rule_kind_ends
        RuleKind.CONTAINS -> R.string.rule_kind_contains
        RuleKind.COUNTRY -> R.string.rule_kind_country
        RuleKind.SENDER -> R.string.rule_kind_sender
        RuleKind.ADVANCED -> R.string.rule_kind_advanced
    }
)

@Composable
private fun digitsLabel(kind: RuleKind): String = stringResource(
    when (kind) {
        RuleKind.STARTS_WITH -> R.string.rule_digits_starts
        RuleKind.ENDS_WITH -> R.string.rule_digits_ends
        RuleKind.CONTAINS -> R.string.rule_digits_contains
        else -> R.string.rule_digits_number
    }
)

@Composable
private fun digitsHelp(kind: RuleKind): String = stringResource(
    when (kind) {
        RuleKind.STARTS_WITH -> R.string.rule_digits_starts_help
        RuleKind.ENDS_WITH -> R.string.rule_digits_ends_help
        RuleKind.CONTAINS -> R.string.rule_digits_contains_help
        else -> R.string.rule_digits_number_help
    }
)
