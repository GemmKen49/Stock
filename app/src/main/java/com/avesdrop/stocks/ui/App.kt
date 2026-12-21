package com.avesdrop.stocks.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.avesdrop.stocks.data.GameViewModel
import com.avesdrop.stocks.engine.Difficulty

@Composable
fun StockBossApp(vm: GameViewModel, onStartRun: (Difficulty) -> Unit) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var starting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.banners.collect { msg ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(msg)
        }
    }
    LaunchedEffect(snap != null) {
        if (snap != null) starting = false
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val s = snap
        when {
            !ready -> Loading("Loading market\u2026")
            starting && s == null -> Loading("Building a fictional market\u2026")
            s == null -> Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                StartScreen(
                    history = history,
                    onStart = { d ->
                        if (!starting) {
                            starting = true
                            onStartRun(d)
                        }
                    },
                )
            }
            else -> MainScreen(s, vm, snackbar)
        }
    }
}

@Composable
private fun Loading(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator()
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
