package com.avesdrop.stocks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.avesdrop.stocks.data.GameViewModel
import com.avesdrop.stocks.engine.GameSetup

private enum class Page { HOME, SETUP, HISTORY }

@Composable
fun StockBossApp(vm: GameViewModel, onStartRun: (GameSetup) -> Unit) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val toast = remember { ToastState() }
    var starting by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    var detail by rememberSaveable { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        vm.banners.collect { msg -> toast.show(msg, 4000) }
    }
    LaunchedEffect(snap != null) {
        if (snap != null) {
            starting = false
            page = Page.HOME
            detail = null
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val s = snap
        when {
            !ready -> Loading("Loading market\u2026")
            starting && s == null -> Loading("Building a fictional market\u2026")
            s == null -> Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                val d = detail
                when {
                    page == Page.SETUP -> SetupScreen(
                        onBack = { page = Page.HOME },
                        onEnter = { setup ->
                            if (!starting) {
                                starting = true
                                onStartRun(setup)
                            }
                        },
                    )
                    page == Page.HISTORY && d != null && d in history.indices ->
                        RunDetailScreen(history[d], onBack = { detail = null })
                    page == Page.HISTORY -> HistoryScreen(
                        history,
                        onBack = { page = Page.HOME },
                        onOpen = { detail = it },
                    )
                    else -> HomeScreen(
                        history,
                        onStartSimulation = { page = Page.SETUP },
                        onOpenHistory = { page = Page.HISTORY },
                    )
                }
            }
            else -> MainScreen(s, vm, toast)
        }
    }
}

@Composable
private fun Loading(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator()
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
