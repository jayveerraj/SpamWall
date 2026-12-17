package com.jayveerraj.spamwall.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jayveerraj.spamwall.R

private const val TAB_ANIMATION_MS = 220

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SpamWallTheme { SpamWallScreen() }
        }
    }
}

private enum class Tab(@StringRes val title: Int, val selectedIcon: ImageVector, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home),
    RULES(R.string.tab_rules, Icons.AutoMirrored.Filled.List, Icons.AutoMirrored.Outlined.List),
    LISTS(R.string.tab_lists, Icons.Filled.Share, Icons.Outlined.Share),
    HISTORY(R.string.tab_history, Icons.Filled.Call, Icons.Outlined.Call),
}

@Composable
private fun SpamWallScreen(model: MainViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { index, item ->
                    val selected = tab == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { tab = index },
                        icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.title)) },
                    )
                }
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = Tab.entries[tab],
            // Keeps focused fields above the keyboard without counting the bottom bar's space twice.
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            transitionSpec = {
                val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                val enter = fadeIn(tween(TAB_ANIMATION_MS)) +
                    slideInHorizontally(tween(TAB_ANIMATION_MS)) { width -> direction * width / 12 }
                val exit = fadeOut(tween(TAB_ANIMATION_MS / 2)) +
                    slideOutHorizontally(tween(TAB_ANIMATION_MS)) { width -> -direction * width / 12 }
                enter togetherWith exit
            },
            label = "tab",
        ) { current ->
            when (current) {
                Tab.HOME -> HomeScreen(model, onShowHistory = { tab = Tab.HISTORY.ordinal })
                Tab.RULES -> RulesScreen(model)
                Tab.LISTS -> ListsScreen(model)
                Tab.HISTORY -> HistoryScreen(model)
            }
        }
    }
}