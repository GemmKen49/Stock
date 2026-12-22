# Stock Boss

Offline Android game: trade a fictional stock market in real time, survive crashes, outsmart AI traders and grow your
bankroll to the target before you go broke. One run, no do-overs.

* Package: `com.avesdrop.stocks`
* Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9, JDK 17, Jetpack Compose (Material 3), min SDK 26, target SDK 35
* No internet permission. All state is stored in a single JSON save file in app-private storage.

## How the game works

* 24 generated fictional stocks across 6 sectors (blue chips, growth, cyclicals, penny and meme stocks).
* 16 AI traders (momentum, value, contrarian, panic sellers, whales, noise, insiders, leveraged funds). Their orders move
  prices and their trades are visible in the Traders tab.
* Market regimes, news events, sector booms and slumps, bubbles that burst, bankruptcies, flash crashes, credit crunches
  and contagion. Most crashes are preceded by warning headlines; some are not, and some warnings are false alarms.
* Real-time clock: one trading day is 30 seconds of real time (`Cfg.TICKS_PER_DAY * Cfg.TICK_MS`). The simulation is a pure
  function of the wall clock and a seed, so it catches up exactly after the app was closed. A WorkManager job wakes the
  app roughly every 15 minutes to advance the market and post alerts (crash warnings, margin calls, stop-loss fills).
* Long, short and margin (3x max). Below 20% equity the broker liquidates your biggest position. Stop-loss and
  take-profit orders keep working while the app is closed.
* Costs: daily overhead, commissions, 8% margin interest, 3% short-borrow fee, price impact and slippage.
* Win by reaching the target; lose when net worth hits zero. Finished runs are kept in a history list.

## Code layout

* `engine/`: pure Kotlin simulation (no Android imports). `Sim` (market, events, crashes, player account),
  `TraderAI`, `World` (generation), `Snapshot` (immutable view models for the UI).
* `data/`: JSON save store, repository (catch-up to real time), ViewModel, notifications and the background worker.
* `ui/`: Compose screens and a small custom chart toolkit.
* `app/src/test`: engine unit tests and a save-format round-trip test.

## Build

```
./gradlew testDebugUnitTest assembleRelease
```

CI builds with the workflow `.github/workflows/build-apk.yml` (kept outside this ZIP on purpose). Signing uses the
environment variables `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`; without them the release build
falls back to the debug key so the APK is still installable.

## Modes and setup

Home -> Start Simulation -> setup -> Enter Simulation. Modes: Goal run, Timed + goal, Timed leaderboard
(finish #1 against the 16 AI traders when time is up). Difficulties: Easy, Normal, Hard, Custom
(sliders for starting cash, goal and time limit; the goal is always at least 50% above the starting cash).
Finished runs get a score (progress, win bonus, speed, discipline, margin-call penalty, multipliers) and
appear in the full-screen History with per-run details.
