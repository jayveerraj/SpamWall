package com.jayveerraj.spamwall.ui

import android.app.role.RoleManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.screening.Evaluation
import com.jayveerraj.spamwall.screening.Screener

@Composable
fun HomeScreen(model: MainViewModel, modifier: Modifier = Modifier) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val ruleSet by model.ruleSet.collectAsStateWithLifecycle()

    Column(modifier.verticalScroll(rememberScrollState())) {
        ScreenTitle(stringResource(R.string.app_name))
        RoleCard(protectionOn = settings.enabled, ruleCount = ruleSet?.size ?: 0)

        SwitchRow(
            title = stringResource(R.string.setting_enabled),
            checked = settings.enabled,
            onCheckedChange = { on -> model.updateSettings { it.copy(enabled = on) } },
        )
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        SwitchRow(
            title = stringResource(R.string.setting_block_hidden),
            summary = stringResource(R.string.setting_block_hidden_summary),
            checked = settings.blockHidden,
            onCheckedChange = { on -> model.updateSettings { it.copy(blockHidden = on) } },
        )
        val canVerify = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        SwitchRow(
            title = stringResource(R.string.setting_block_unverified),
            summary = stringResource(if (canVerify) R.string.setting_block_unverified_summary else R.string.setting_needs_android_11),
            checked = settings.blockUnverified && canVerify,
            enabled = canVerify,
            onCheckedChange = { on -> model.updateSettings { it.copy(blockUnverified = on) } },
        )
        val repeatMinutes = (Screener.REPEAT_WINDOW_MS / 60_000).toInt()
        SwitchRow(
            title = stringResource(R.string.setting_allow_repeated),
            summary = pluralStringResource(R.plurals.setting_allow_repeated_summary, repeatMinutes, repeatMinutes),
            checked = settings.allowRepeated,
            onCheckedChange = { on -> model.updateSettings { it.copy(allowRepeated = on) } },
        )
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
        NumberTester(model)
    }
}

@Composable
private fun RoleCard(protectionOn: Boolean, ruleCount: Int) {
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
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            when {
                !roleHeld -> {
                    Text(stringResource(R.string.role_missing_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.role_missing_text), modifier = Modifier.padding(top = 4.dp))
                    if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                        Button(
                            onClick = { requestRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)) },
                            modifier = Modifier.padding(top = 12.dp),
                        ) { Text(stringResource(R.string.role_request)) }
                    } else {
                        Text(stringResource(R.string.role_unavailable), modifier = Modifier.padding(top = 8.dp))
                    }
                }
                protectionOn -> {
                    Text(stringResource(R.string.status_active), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.status_rule_count, ruleCount), modifier = Modifier.padding(top = 4.dp))
                }
                else -> Text(stringResource(R.string.status_paused), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun NumberTester(model: MainViewModel) {
    val settings by model.settings.collectAsStateWithLifecycle()
    val ruleSet by model.ruleSet.collectAsStateWithLifecycle()
    var number by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<Evaluation?>(null) }

    LaunchedEffect(number, settings, ruleSet) {
        result = if (number.isBlank()) null else model.test(number)
    }

    Column(Modifier.padding(16.dp)) {
        Text(stringResource(R.string.test_title), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = number,
            onValueChange = { number = it },
            label = { Text(stringResource(R.string.test_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        result?.let { evaluation ->
            evaluation.number?.let {
                Text(
                    stringResource(R.string.test_read_as, it.display),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Text(verdictText(evaluation.verdict), modifier = Modifier.padding(top = 4.dp))
        }
    }
}
