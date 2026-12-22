package com.avesdrop.stocks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avesdrop.stocks.engine.Cfg
import com.avesdrop.stocks.engine.RunRecord
import com.avesdrop.stocks.engine.Status

@Composable
fun HomeScreen(
    history: List<RunRecord>,
    onStartSimulation: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("STOCK BOSS", fontSize = 34.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            Text(
                "Fictional market. Real-time clock. One run, no do-overs.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Button(onClick = onStartSimulation, modifier = Modifier.fillMaxWidth().height(58.dp)) {
            Text("Start Simulation", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        OutlinedButton(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            val best = history.maxOfOrNull { it.score } ?: 0
            Text(
                if (history.isEmpty()) "History" else "History  \u00B7  ${history.size} run${if (history.size == 1) "" else "s"}  \u00B7  best score $best",
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (history.isNotEmpty()) {
            val wins = history.count { it.status == Status.WON }
            Text(
                "$wins win${if (wins == 1) "" else "s"} from ${history.size} run${if (history.size == 1) "" else "s"}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Panel {
            SectionTitle("How it works")
            val rules = listOf(
                "Pick a mode and difficulty, then enter the simulation. The clock starts when you do.",
                "The market runs on a real clock: 1 trading day = ${dayLengthText()}. It keeps running when the app is closed, so protect positions with stop-loss orders.",
                "Every day costs you overhead, plus commissions, 8% margin interest and 3% short-borrow fees.",
                "Leverage up to ${Cfg.MAX_LEVERAGE.toInt()}x. Below ${(Cfg.MAINTENANCE * 100).toInt()}% equity the broker force-liquidates you.",
                "Crashes, bubbles, bankruptcies and squeezes happen. Most crashes have warning signs, but not all.",
                "16 AI traders move prices: momentum chasers, whales, panic sellers, insiders and more.",
            )
            rules.forEach { Text("\u2022  $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
