package com.avesdrop.stocks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.avesdrop.stocks.data.GameViewModel
import com.avesdrop.stocks.engine.Cfg
import com.avesdrop.stocks.engine.Snapshot
import com.avesdrop.stocks.engine.Status
import com.avesdrop.stocks.engine.money

@Composable
fun MainScreen(snap: Snapshot, vm: GameViewModel, toast: ToastState) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var ticker by rememberSaveable { mutableStateOf<String?>(null) }
    var traderId by rememberSaveable { mutableStateOf<Int?>(null) }
    var activity by rememberSaveable { mutableStateOf(false) }
    val say: (String) -> Unit = { msg -> toast.show(msg) }

    BackHandler(enabled = ticker != null || traderId != null || activity) {
        if (ticker != null || traderId != null) {
            ticker = null
            traderId = null
        } else {
            activity = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { Header(snap) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                val items = listOf("Market" to "\uD83D\uDCC8", "Portfolio" to "\uD83D\uDCBC", "Traders" to "\uD83C\uDFE6", "News" to "\uD83D\uDCF0")
                items.forEachIndexed { i, (label, glyph) ->
                    NavigationBarItem(
                        selected = tab == i && ticker == null && traderId == null && !activity,
                        onClick = {
                            tab = i
                            ticker = null
                            traderId = null
                            activity = false
                        },
                        icon = { Text(glyph, fontSize = 20.sp) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
            val t = ticker
            val tr = traderId
            when {
                t != null -> StockDetail(snap, t, vm, onBack = { ticker = null }, onMessage = say)
                tr != null -> TraderDetail(
                    snap, tr,
                    onBack = { traderId = null },
                    onOpenStock = { sym ->
                        traderId = null
                        ticker = sym
                    },
                )
                activity -> ActivityScreen(snap, onBack = { activity = false })
                else -> when (tab) {
                    0 -> MarketTab(snap, onOpen = { ticker = it })
                    1 -> PortfolioTab(snap, vm, onOpen = { ticker = it }, onOpenActivity = { activity = true })
                    2 -> TradersTab(snap, onOpen = { traderId = it })
                    else -> NewsTab(snap, onOpen = { ticker = it })
                }
            }
            ToastHost(toast, Modifier.align(Alignment.TopCenter))
        }
    }

    if (snap.status != Status.PLAYING) EndDialog(snap, onClose = { vm.dismissEnd() })
}

@Composable
private fun Header(snap: Snapshot) {
    val cs = MaterialTheme.colorScheme
    val moodColor = when {
        snap.fear < 30 -> cs.tertiary
        snap.fear < 60 -> cs.primary
        else -> cs.error
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(cs.surface)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                Text("NET WORTH", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, letterSpacing = 1.2.sp)
                Text(money(snap.netWorth), fontSize = 28.sp, fontWeight = FontWeight.Black)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(fmtDay(snap.day), fontWeight = FontWeight.Bold)
                Text("Mood: ${snap.mood}", color = moodColor, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (snap.mode.hasGoal) {
            BarMeter(snap.progress, color = cs.primary, heightDp = 8)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(money(snap.startCash), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Text(
                    "${(snap.progress * 100).toInt()}% of the way to ${money(snap.target)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
        } else {
            val myReturn = snap.netWorth / snap.startCash - 1.0
            val leader = snap.traders.maxOfOrNull { it.returnPct } ?: 0.0
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Rank #${snap.rank} of ${snap.participants}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (snap.rank == 1) cs.tertiary else cs.onSurface,
                )
                Text(
                    "You ${fmtPct(myReturn, 0)}  \u00B7  leader ${fmtPct(maxOf(leader, myReturn), 0)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        if (snap.mode.timed && snap.daysLeft >= 0) {
            val total = snap.timeLimitDays.coerceAtLeast(1)
            BarMeter(1.0 - snap.daysLeft.toDouble() / total, color = cs.secondary, heightDp = 4)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Time left ${fmtSpan(snap.daysLeft)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (snap.daysLeft < total * 0.1) cs.error else cs.onSurfaceVariant,
                )
                Text(realTimeText(snap.daysLeft), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        BarMeter(snap.tickInDay.toDouble() / Cfg.TICKS_PER_DAY, color = cs.outline, track = Color.Transparent, heightDp = 2)
        if (snap.marginWarning) {
            Pill("MARGIN WARNING: equity ${fmtPlainPct(snap.account.marginRatio)} of exposure", cs.error)
        }
    }
}

@Composable
private fun EndDialog(snap: Snapshot, onClose: () -> Unit) {
    val won = snap.status == Status.WON
    val rec = snap.record
    val title = when (snap.status) {
        Status.WON -> "You are the Stock Boss!"
        Status.BANKRUPT -> "Bankrupt"
        Status.TIMEUP -> "Time's up"
        else -> "Run abandoned"
    }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title, fontWeight = FontWeight.Black, color = if (won) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (rec != null && rec.title.isNotEmpty()) {
                    StatLine("Score", "${rec.score}  \u00B7  ${rec.title}", valueColor = MaterialTheme.colorScheme.primary, bold = true)
                }
                if (snap.mode == com.avesdrop.stocks.engine.GameMode.TIMED_RANK) {
                    StatLine("Leaderboard place", "#${rec?.rank ?: snap.rank} of ${snap.participants}")
                }
                StatLine("Final net worth", money(snap.endNetWorth), bold = true)
                StatLine("Peak net worth", money(snap.account.peakNetWorth))
                StatLine("Mode", "${snap.mode.label} \u00B7 ${snap.difficulty.label}")
                StatLine("Time survived", fmtDay(snap.day))
                StatLine("Trades", snap.account.trades.toString())
                StatLine("Margin calls", snap.account.marginCalls.toString())
                StatLine("Fees + interest + overhead", money(snap.account.feesPaid + snap.account.interestPaid + snap.account.overheadPaid))
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Back to menu") } },
        dismissButton = null,
    )
}
