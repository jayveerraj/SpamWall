package com.jayveerraj.spamwall.api

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.lifecycleScope
import com.jayveerraj.spamwall.R
import com.jayveerraj.spamwall.SpamWallApp
import com.jayveerraj.spamwall.ui.SpamWallIcons
import com.jayveerraj.spamwall.ui.SpamWallTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Asks the user whether the app that opened it may use SpamWall's API. Apps must open it for a
 * result: only then does Android tell SpamWall, through [getCallingPackage], which app is asking.
 */
class ConnectAppActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keeps the activity's own window safe too; the dialog's window is covered in FilterObscuredTouches.
        window.decorView.filterTouchesWhenObscured = true

        val caller = callingPackage
        if (caller == null || caller == packageName) {
            finish()
            return
        }
        val connections = (application as SpamWallApp).graph.connections
        val label = appLabel(caller)

        lifecycleScope.launch {
            if (connections.approved(caller) != null) {
                setResult(RESULT_OK)
                finish()
                return@launch
            }
            setContent {
                SpamWallTheme {
                    ConnectDialog(
                        label = label,
                        packageName = caller,
                        onAllow = {
                            lifecycleScope.launch {
                                if (connections.approve(caller, label)) setResult(RESULT_OK)
                                finish()
                            }
                        },
                        onDeny = { finish() },
                    )
                }
            }
        }
    }

    private fun appLabel(packageName: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }
}

@Composable
private fun ConnectDialog(label: String, packageName: String, onAllow: () -> Unit, onDeny: () -> Unit) {
    // Allow only works after a moment, so an app can't open this prompt right under a tap the user
    // was about to make in that app.
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(ARM_DELAY_MS)
        armed = true
    }
    AlertDialog(
        onDismissRequest = onDeny,
        icon = { Icon(SpamWallIcons.Shield, contentDescription = null) },
        title = { Text(stringResource(R.string.connect_title, label)) },
        text = {
            FilterObscuredTouches()
            Column {
                Text(packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.connect_text, label), modifier = Modifier.padding(top = 12.dp))
                listOf(R.string.connect_check, R.string.connect_rules, R.string.connect_log, R.string.connect_history).forEach {
                    Text("• " + stringResource(it), modifier = Modifier.padding(top = 4.dp))
                }
                Text(
                    stringResource(R.string.connect_revoke),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onAllow, enabled = armed) { Text(stringResource(R.string.connect_allow)) } },
        dismissButton = { TextButton(onClick = onDeny) { Text(stringResource(R.string.connect_deny)) } },
    )
}

/**
 * Drops touches while another app draws over the dialog, so it can't trick the user into
 * tapping Allow. The dialog has its own window, which the activity's setting doesn't cover.
 */
@Composable
private fun FilterObscuredTouches() {
    val view = LocalView.current
    SideEffect {
        view.filterTouchesWhenObscured = true
        (view.parent as? DialogWindowProvider)?.window?.decorView?.filterTouchesWhenObscured = true
    }
}

private const val ARM_DELAY_MS = 500L
