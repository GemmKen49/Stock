package com.avesdrop.stocks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.avesdrop.stocks.engine.LogKind
import com.avesdrop.stocks.engine.Snapshot

/** Full-screen layer listing everything that happened to your account, newest first. */
@Composable
fun ActivityScreen(snap: Snapshot, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val list = when (filter) {
        1 -> snap.log.filter { it.kind == LogKind.TRADE }
        2 -> snap.log.filter { it.kind == LogKind.STOP }
        3 -> snap.log.filter { it.kind == LogKind.MARGIN || it.kind == LogKind.SYSTEM }
        else -> snap.log
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("\u2039 Back to portfolio") } }
        item { SectionTitle("Activity (${snap.log.size})") }
        item { ChoiceChips(listOf("All", "Trades", "Stops", "Margin & system"), filter, { filter = it }) }
        if (list.isEmpty()) {
            item { Text("Nothing here yet.", color = cs.onSurfaceVariant) }
        }
        items(list, key = { it.id }) { l ->
            val c = when (l.kind) {
                LogKind.MARGIN -> cs.error
                LogKind.STOP -> cs.primary
                else -> cs.onSurface
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(fmtDay(l.day), Modifier.width(64.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Text(l.text, style = MaterialTheme.typography.bodySmall, color = c)
            }
            HorizontalDivider(color = cs.outlineVariant)
        }
    }
}
