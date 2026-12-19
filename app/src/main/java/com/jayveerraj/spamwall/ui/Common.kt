package com.jayveerraj.spamwall.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.rules.MessageType
import com.jayveerraj.spamwall.rules.RuleAction
import com.jayveerraj.spamwall.rules.RuleSpec
import com.jayveerraj.spamwall.rules.Verdict
import com.jayveerraj.spamwall.rules.VerdictReason
import java.util.Locale

@Composable
fun actionLabel(action: RuleAction): String = stringResource(
    when (action) {
        RuleAction.BLOCK -> R.string.action_block
        RuleAction.SILENCE -> R.string.action_silence
        RuleAction.ALLOW -> R.string.action_allow
    }
)

/** "Promotional"; null is any type. */
@Composable
fun messageTypeLabel(type: MessageType?): String = stringResource(
    when (type) {
        null -> R.string.message_type_any
        MessageType.PROMOTIONAL -> R.string.message_type_promotional
        MessageType.SERVICE -> R.string.message_type_service
        MessageType.TRANSACTIONAL -> R.string.message_type_transactional
        MessageType.GOVERNMENT -> R.string.message_type_government
    }
)

/** A label written for the start of a sentence, lowered to use it in the middle of one. */
fun String.inSentence(): String = lowercase(Locale.getDefault())

@Composable
private fun ruleName(rule: RuleSpec): String {
    val name = rule.label.ifBlank { rule.pattern }
    return rule.source?.let { stringResource(R.string.rule_from_list, name, it) } ?: name
}

/**
 * One sentence explaining what SpamWall does (or did) with a call or message. For
 * [VerdictReason.REPORTED], [reporter] names the connected app that decided and the rule's label
 * holds its note.
 */
@Composable
fun verdictText(verdict: Verdict, reporter: String? = null): String = when (verdict.reason) {
    VerdictReason.DISABLED -> stringResource(R.string.verdict_disabled)
    VerdictReason.NO_MATCH -> stringResource(R.string.verdict_no_match)
    VerdictReason.HIDDEN -> stringResource(R.string.verdict_hidden)
    VerdictReason.UNVERIFIED -> stringResource(R.string.verdict_unverified)
    VerdictReason.REPEATED -> stringResource(R.string.verdict_repeated)
    VerdictReason.UNKNOWN -> stringResource(
        if (verdict.action == RuleAction.BLOCK) R.string.verdict_unknown_blocked else R.string.verdict_unknown_silenced
    )
    VerdictReason.QUIET_HOURS -> stringResource(
        if (verdict.action == RuleAction.BLOCK) R.string.verdict_quiet_hours_blocked else R.string.verdict_quiet_hours_silenced
    )
    // Only connected apps read this, for a reason from a newer SpamWall.
    VerdictReason.OTHER -> actionLabel(verdict.action)
    VerdictReason.RULE, VerdictReason.REPORTED -> {
        val name = if (verdict.reason == VerdictReason.REPORTED) {
            val app = reporter ?: stringResource(R.string.unknown_app)
            verdict.rule?.label?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.reported_with_note, app, it) } ?: app
        } else {
            verdict.rule?.let { ruleName(it) }.orEmpty()
        }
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
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = modifier.padding(horizontal = 16.dp, vertical = 16.dp))
}

/** Material symbols that material-icons-core lacks, drawn from their 24dp paths. */
object SpamWallIcons {
    val Shield = icon("Shield", "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12L21,5l-9,-4z")
    val VerifiedUser = icon(
        "VerifiedUser",
        "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12L21,5l-9,-4zM10,17l-4,-4 1.41,-1.41L10,14.17l6.59,-6.59L18,9l-8,8z",
    )
    val Block = icon(
        "Block",
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM4,12c0,-4.42 3.58,-8 8,-8 1.85,0 3.55,0.63 4.9,1.69" +
            "L5.69,16.9C4.63,15.55 4,13.85 4,12zM12,20c-1.85,0 -3.55,-0.63 -4.9,-1.69L18.31,7.1C19.37,8.45 20,10.15 20,12c0,4.42 -3.58,8 -8,8z",
    )
    val VolumeOff = icon(
        "VolumeOff",
        "M16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v2.21l2.45,2.45c0.03,-0.2 0.05,-0.41 0.05,-0.63zM19,12c0,0.94 -0.2,1.82 -0.54,2.64" +
            "l1.51,1.51C20.63,14.91 21,13.5 21,12c0,-4.28 -2.99,-7.86 -7,-8.77v2.06c2.89,0.86 5,3.54 5,6.71zM4.27,3L3,4.27 7.73,9H3v6h4l5,5" +
            "v-6.73l4.25,4.25c-0.67,0.52 -1.42,0.93 -2.25,1.18v2.06c1.38,-0.31 2.63,-0.95 3.69,-1.81L19.73,21 21,19.73l-9,-9L4.27,3z" +
            "M12,4L9.91,6.09 12,8.18V4z",
    )
    val Bedtime = icon(
        "Bedtime",
        "M12.34,2.02C6.59,1.82 2,6.42 2,12c0,5.52 4.48,10 10,10 3.71,0 6.93,-2.02 8.66,-5.02 -7.51,-0.25 -12.09,-8.43 -8.32,-14.96z",
    )

    private fun icon(name: String, path: String) = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black)).build()
}

@Immutable
data class ActionStyle(val icon: ImageVector, val container: Color, val content: Color)

@Composable
fun actionStyle(action: RuleAction, strong: Boolean = false): ActionStyle {
    val colors = MaterialTheme.colorScheme
    return when (action) {
        RuleAction.BLOCK -> if (strong) ActionStyle(SpamWallIcons.Block, colors.error, colors.onError)
        else ActionStyle(SpamWallIcons.Block, colors.errorContainer, colors.onErrorContainer)
        RuleAction.SILENCE -> if (strong) ActionStyle(SpamWallIcons.VolumeOff, colors.tertiary, colors.onTertiary)
        else ActionStyle(SpamWallIcons.VolumeOff, colors.tertiaryContainer, colors.onTertiaryContainer)
        RuleAction.ALLOW -> if (strong) ActionStyle(Icons.Filled.Check, colors.primary, colors.onPrimary)
        else ActionStyle(Icons.Filled.Check, colors.primaryContainer, colors.onPrimaryContainer)
    }
}

/** An icon centered in a tinted circle, used as the leading visual of cards and empty states. */
@Composable
fun TintedIcon(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
) {
    Box(modifier.size(size).background(containerColor, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(iconSize))
    }
}

/** A small rounded label naming what happens to a call. */
@Composable
fun ActionPill(action: RuleAction, modifier: Modifier = Modifier, strong: Boolean = false) {
    val style = actionStyle(action, strong)
    Surface(modifier = modifier, shape = CircleShape, color = style.container, contentColor = style.content) {
        Text(
            actionLabel(action),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        modifier = modifier,
        enter = fadeIn(tween(400)) + scaleIn(tween(400), initialScale = 0.94f),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TintedIcon(
                icon,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                size = 88.dp,
                iconSize = 44.dp,
            )
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}