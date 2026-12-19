package com.jayveerraj.spamwall.ui

import android.app.role.RoleManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.data.ConnectedApp
import com.jayveerraj.spamwall.data.ScreeningEvent
import com.jayveerraj.spamwall.rules.Channel
import com.jayveerraj.spamwall.rules.QuietHours
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.ScreeningSettings
import com.jayveerraj.spamwall.screening.Evaluation
import com.jayveerraj.spamwall.screening.Screener
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private const val RECENT_COUNT = 3

@Composable
fun HomeScreen(model: MainViewModel, modifier: Modifier = Modifier, onShowHistory: () -> Unit = {}) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val ruleSets by model.ruleSets.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val appLabels by model.appLabels.collectAsStateWithLifecycle()
    val connectedApps by model.connectedApps.collectAsStateWithLifecycle()
    val stoppedToday = remember(history) {
        val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        history.count { it.time >= startOfDay && it.action != RuleAction.ALLOW }
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        ScreenTitle(stringResource(R.string.app_name))
        StatusCard(protectionOn = settings.enabled, ruleCount = ruleSets?.size ?: 0, stoppedToday = stoppedToday)
        SectionTitle(stringResource(R.string.home_settings_title))
        QuickToggles(settings, model::updateSettings)
        QuietHoursCard(settings.quietHours) { transform -> model.updateSettings { it.copy(quietHours = transform(it.quietHours)) } }
        Spacer(Modifier.height(16.dp))
        NumberTester(model)
        ConnectedApps(connectedApps, onDisconnect = model::disconnect)
        RecentlyBlocked(history.take(RECENT_COUNT), appLabels, onShowHistory)
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp),
    )
}

@Composable
private fun StatusCard(protectionOn: Boolean, ruleCount: Int, stoppedToday: Int) {
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    fun held() = roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    var roleHeld by remember { mutableStateOf(held()) }
    LifecycleResumeEffect(Unit) {
        roleHeld = held()
        onPauseOrDispose { }
    }
    val requestRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { roleHeld = held() }

    val active = roleHeld && protectionOn
    val colors = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        if (active) colors.primaryContainer else colors.errorContainer,
        animationSpec = tween(400),
        label = "statusContainer",
    )
    val contentColor by animateColorAsState(
        if (active) colors.onPrimaryContainer else colors.onErrorContainer,
        animationSpec = tween(400),
        label = "statusContent",
    )

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
    ) {
        Column(Modifier.animateContentSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShieldBadge(active = active, tint = contentColor)
                Column(Modifier.weight(1f)) {
                    val title = when {
                        !roleHeld -> R.string.role_missing_title
                        protectionOn -> R.string.status_active
                        else -> R.string.status_paused
                    }
                    Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                    val subtitle = when {
                        !roleHeld -> stringResource(R.string.role_missing_text)
                        protectionOn -> stringResource(R.string.status_rule_count, ruleCount)
                        else -> stringResource(R.string.status_paused_text)
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (roleHeld) {
                BlockedTodayStat(stoppedToday, Modifier.padding(top = 16.dp))
            } else if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                Button(
                    onClick = { requestRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)) },
                    modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
                ) { Text(stringResource(R.string.role_request)) }
            } else {
                Text(stringResource(R.string.role_unavailable), modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun ShieldBadge(active: Boolean, tint: Color) {
    // Stops the pulse while the card is scrolled out of view.
    var onScreen by remember { mutableStateOf(true) }
    Box(
        Modifier.size(84.dp).onGloballyPositioned { onScreen = it.boundsInWindow().height > 0f },
        contentAlignment = Alignment.Center,
    ) {
        if (active && onScreen) PulseRing(tint)
        Box(
            Modifier.size(64.dp).background(tint.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(targetState = active, label = "shieldIcon") { on ->
                Icon(
                    if (on) SpamWallIcons.VerifiedUser else SpamWallIcons.Shield,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
    }
}

/** A single circle that slowly grows and fades behind the shield while protection is active. */
@Composable
private fun PulseRing(color: Color) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "pulseProgress",
    )
    // Read in the layer block so each frame only redraws, never recomposes.
    Box(
        Modifier
            .size(64.dp)
            .graphicsLayer {
                val scale = 1f + 0.3f * progress.value
                scaleX = scale
                scaleY = scale
                alpha = 0.35f * (1f - progress.value)
            }
            .background(color, CircleShape)
    )
}

@Composable
private fun BlockedTodayStat(count: Int, modifier: Modifier = Modifier) {
    // Starts from zero so the number counts up whenever Home is shown.
    var target by remember { mutableIntStateOf(0) }
    LaunchedEffect(count) { target = count }
    val shown by animateIntAsState(target, animationSpec = tween(900, easing = FastOutSlowInEasing), label = "blockedToday")
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(shown.toString(), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Text(pluralStringResource(R.plurals.home_stopped_today, count), style = MaterialTheme.typography.bodyMedium)
    }
}

private class QuickToggle(
    val label: String,
    val icon: ImageVector,
    val checked: Boolean,
    val summary: String? = null,
    val enabled: Boolean = true,
    val disabledState: String? = null,
    /** Shown instead of On / Off, for a tile with more than two states. */
    val state: String? = null,
    val onChange: (Boolean) -> Unit,
)

/** Off (ring), then silence, then block, then off again. */
private fun RuleAction.nextUnknownCallersAction(): RuleAction = when (this) {
    RuleAction.ALLOW -> RuleAction.SILENCE
    RuleAction.SILENCE -> RuleAction.BLOCK
    RuleAction.BLOCK -> RuleAction.ALLOW
}

@Composable
private fun QuickToggles(settings: ScreeningSettings, update: ((ScreeningSettings) -> ScreeningSettings) -> Unit) {
    val canVerify = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val repeatMinutes = (Screener.REPEAT_WINDOW_MS / 60_000).toInt()
    val toggles = listOf(
        QuickToggle(
            label = stringResource(R.string.setting_enabled),
            icon = SpamWallIcons.Shield,
            checked = settings.enabled,
        ) { on -> update { it.copy(enabled = on) } },
        QuickToggle(
            label = stringResource(R.string.setting_unknown_callers),
            icon = if (settings.unknownCallers == RuleAction.ALLOW) Icons.Filled.Person else actionStyle(settings.unknownCallers).icon,
            checked = settings.unknownCallers != RuleAction.ALLOW,
            summary = stringResource(R.string.setting_unknown_callers_summary),
            state = if (settings.unknownCallers == RuleAction.ALLOW) null else actionLabel(settings.unknownCallers),
        ) { update { it.copy(unknownCallers = it.unknownCallers.nextUnknownCallersAction()) } },
        QuickToggle(
            label = stringResource(R.string.setting_quiet_now),
            icon = SpamWallIcons.Bedtime,
            checked = settings.quietHours.manual,
            summary = stringResource(R.string.setting_quiet_now_summary, actionLabel(settings.quietHours.action).inSentence()),
            state = if (settings.quietHours.manual) actionLabel(settings.quietHours.action) else null,
        ) { on -> update { it.copy(quietHours = it.quietHours.copy(manual = on)) } },
        QuickToggle(
            label = stringResource(R.string.setting_block_hidden),
            icon = Icons.Filled.Lock,
            checked = settings.blockHidden,
            summary = stringResource(R.string.setting_block_hidden_summary),
        ) { on -> update { it.copy(blockHidden = on) } },
        QuickToggle(
            label = stringResource(R.string.setting_block_unverified),
            icon = Icons.Filled.Warning,
            checked = settings.blockUnverified && canVerify,
            summary = stringResource(R.string.setting_block_unverified_summary),
            enabled = canVerify,
            disabledState = stringResource(R.string.setting_needs_android_11),
        ) { on -> update { it.copy(blockUnverified = on) } },
        QuickToggle(
            label = stringResource(R.string.setting_allow_repeated),
            icon = Icons.Filled.Refresh,
            checked = settings.allowRepeated,
            summary = pluralStringResource(R.plurals.setting_allow_repeated_summary, repeatMinutes, repeatMinutes),
        ) { on -> update { it.copy(allowRepeated = on) } },
    )
    // The tiles are too small for the long explanations, so the last toggled one is explained below the grid.
    var explained by rememberSaveable { mutableStateOf<Int?>(null) }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        toggles.withIndex().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (index, toggle) ->
                    ToggleTile(toggle, onToggled = { explained = index }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        AnimatedContent(
            targetState = explained?.let { toggles[it].summary },
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) },
            label = "toggleSummary",
        ) { summary ->
            if (summary != null) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ToggleTile(toggle: QuickToggle, onToggled: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "tileScale")
    val checked = toggle.checked
    val container by animateColorAsState(if (checked) colors.primaryContainer else colors.surfaceContainerHigh, label = "tileContainer")
    val content by animateColorAsState(if (checked) colors.onPrimaryContainer else colors.onSurface, label = "tileContent")
    val iconContainer by animateColorAsState(if (checked) colors.primary else colors.surfaceContainerHighest, label = "tileIconContainer")
    val iconContent by animateColorAsState(if (checked) colors.onPrimary else colors.onSurfaceVariant, label = "tileIconContent")

    Surface(
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = if (toggle.enabled) 1f else 0.6f
        },
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = content,
    ) {
        Column(
            Modifier
                .toggleable(
                    value = checked,
                    interactionSource = interactionSource,
                    indication = ripple(),
                    enabled = toggle.enabled,
                    role = Role.Switch,
                ) { on ->
                    haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    toggle.onChange(on)
                    onToggled()
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TintedIcon(toggle.icon, containerColor = iconContainer, contentColor = iconContent)
            Column {
                Text(toggle.label, style = MaterialTheme.typography.titleSmall)
                val state = when {
                    !toggle.enabled && toggle.disabledState != null -> toggle.disabledState
                    toggle.state != null -> toggle.state
                    checked -> stringResource(R.string.state_on)
                    else -> stringResource(R.string.state_off)
                }
                Text(
                    state,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (checked) content else colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** The quiet hours schedule, and the action shared with "Quiet now". */
@Composable
private fun QuietHoursCard(quiet: QuietHours, update: ((QuietHours) -> QuietHours) -> Unit) {
    // Which end of the window is being picked: true for the start, false for the end.
    var picking by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val now by produceState(Instant.now()) {
        while (true) {
            delay(30_000)
            value = Instant.now()
        }
    }
    val activeNow = quiet.isActive(now, ZoneId.systemDefault())
    val locale = LocalLocale.current.platformLocale
    val weekDays = remember(locale) { localWeek(locale) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.quiet_hours_title), style = MaterialTheme.typography.titleMedium)
                    val days = when (quiet.days.size) {
                        0 -> stringResource(R.string.quiet_hours_no_days)
                        DayOfWeek.entries.size -> stringResource(R.string.quiet_hours_every_day)
                        else -> weekDays.filter { it in quiet.days }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
                    }
                    Text(
                        if (quiet.scheduled) stringResource(R.string.quiet_hours_schedule, clockText(quiet.start), clockText(quiet.end), days)
                        else stringResource(R.string.state_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (activeNow) {
                        Text(
                            stringResource(R.string.quiet_hours_on_now),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Switch(checked = quiet.scheduled, onCheckedChange = { on -> update { it.copy(scheduled = on) } })
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picking = true }, enabled = quiet.scheduled, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.quiet_hours_from, clockText(quiet.start)))
                }
                OutlinedButton(onClick = { picking = false }, enabled = quiet.scheduled, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.quiet_hours_to, clockText(quiet.end)))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                weekDays.forEach { day ->
                    DayToggle(day, checked = day in quiet.days, enabled = quiet.scheduled) { on ->
                        update { it.copy(days = if (on) it.days + day else it.days - day) }
                    }
                }
            }
            Text(
                stringResource(R.string.quiet_hours_action),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 16.dp),
            )
            val actions = listOf(RuleAction.SILENCE, RuleAction.BLOCK)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                actions.forEachIndexed { index, action ->
                    SegmentedButton(
                        selected = quiet.action == action,
                        onClick = { update { it.copy(action = action) } },
                        shape = SegmentedButtonDefaults.itemShape(index, actions.size),
                    ) { Text(actionLabel(action)) }
                }
            }
            Text(
                stringResource(R.string.quiet_hours_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }

    picking?.let { start ->
        TimeDialog(
            initial = if (start) quiet.start else quiet.end,
            onDismiss = { picking = null },
            onConfirm = { time ->
                update { if (start) it.copy(start = time) else it.copy(end = time) }
                picking = null
            },
        )
    }
}

/** The days of the week in the order the user's locale starts the week. */
private fun localWeek(locale: Locale): List<DayOfWeek> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return List(7) { first.plus(it.toLong()) }
}

@Composable
private fun DayToggle(day: DayOfWeek, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(if (checked) colors.primary else colors.surfaceContainerHighest, label = "dayContainer")
    val content by animateColorAsState(if (checked) colors.onPrimary else colors.onSurfaceVariant, label = "dayContent")
    val locale = LocalLocale.current.platformLocale
    val name = day.getDisplayName(TextStyle.FULL, locale)
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .semantics { contentDescription = name }
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(day.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** [time] as the phone shows times, following its 12 / 24-hour setting. */
@Composable
private fun clockText(time: LocalTime): String {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val pattern = DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hma")
    return time.format(DateTimeFormatter.ofPattern(pattern, locale))
}

@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(initial.hour, initial.minute, DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun NumberTester(model: MainViewModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val ruleSets by model.ruleSets.collectAsStateWithLifecycle()
    var number by rememberSaveable { mutableStateOf("") }
    var channel by rememberSaveable { mutableStateOf(Channel.CALL) }
    var result by remember { mutableStateOf<Evaluation?>(null) }
    // The last result stays in place while its panel collapses, so it can animate out.
    var showResult by remember { mutableStateOf(false) }

    LaunchedEffect(number, channel, settings, ruleSets) {
        if (number.isBlank()) {
            showResult = false
        } else {
            result = model.test(channel, number)
            showResult = true
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.test_title), style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Channel.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = channel == option,
                        onClick = { channel = option },
                        shape = SegmentedButtonDefaults.itemShape(index, Channel.entries.size),
                    ) {
                        Text(stringResource(if (option == Channel.CALL) R.string.channel_call else R.string.channel_message))
                    }
                }
            }
            // A new key resets the field so it picks up the other keyboard type.
            key(channel) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text(stringResource(if (channel == Channel.CALL) R.string.test_hint else R.string.test_hint_message)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (channel == Channel.CALL) KeyboardType.Phone else KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            AnimatedVisibility(
                visible = showResult,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                result?.let { evaluation -> TestResult(evaluation) }
            }
        }
    }
}

@Composable
private fun TestResult(evaluation: Evaluation) {
    Column(Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionPill(evaluation.verdict.action, strong = true)
            evaluation.display?.let {
                Text(
                    stringResource(R.string.test_read_as, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(verdictText(evaluation.verdict), modifier = Modifier.padding(top = 8.dp))
    }
}

/** Apps the user allowed to use SpamWall, each with a way to take that back. Hidden while there are none. */
@Composable
private fun ConnectedApps(apps: List<ConnectedApp>, onDisconnect: (ConnectedApp) -> Unit) {
    if (apps.isEmpty()) return
    var confirming by remember { mutableStateOf<ConnectedApp?>(null) }

    SectionTitle(stringResource(R.string.home_connected_title))
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        apps.forEach { app ->
            key(app.packageName) {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = { Text(app.label) },
                        supportingContent = { Text(app.packageName) },
                        trailingContent = {
                            TextButton(onClick = { confirming = app }) { Text(stringResource(R.string.connected_disconnect)) }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }

    confirming?.let { app ->
        AlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(R.string.connected_disconnect_title, app.label)) },
            text = { Text(stringResource(R.string.connected_disconnect_text)) },
            confirmButton = {
                TextButton(onClick = {
                    onDisconnect(app)
                    confirming = null
                }) { Text(stringResource(R.string.connected_disconnect)) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun RecentlyBlocked(events: List<ScreeningEvent>, appLabels: Map<String, String>, onShowHistory: () -> Unit) {
    if (events.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.home_recent_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        TextButton(onClick = onShowHistory) { Text(stringResource(R.string.home_see_all)) }
    }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        events.forEach { event ->
            key(event.id) { ScreeningEventCard(event, appLabels, onClick = onShowHistory) }
        }
    }
}