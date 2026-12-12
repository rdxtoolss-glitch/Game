# Block Brain

A complete, offline block-puzzle game for Android. Pure Java, plain Gradle,
zero external libraries, zero image assets — every pixel is drawn with
`Canvas` and every sound is synthesized in code.

**Package:** `com.mobodevs.blockbrain` · **minSdk 21** · **targetSdk 34** · **portrait only**
**Permissions:** `VIBRATE` only (deliberately **no INTERNET**).
**Version:** 1.0.0 (version code 1).

## Build

```bash
./gradlew assembleDebug          # or open in AndroidIDE and build
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Requires JDK 17 and Android SDK platform 34 (AndroidIDE provides both).

### Troubleshooting: "No matching variant of com.android.tools.build:gradle"

This error means **Gradle itself is running on Java 8** — AGP 8.x requires the
Gradle daemon to run on **JDK 17+** (this is about the JVM that launches
Gradle, not the `compileOptions` in `app/build.gradle`). Fixes:

1. **Just use `./gradlew`** — the wrapper script probes common install
   locations and switches `JAVA_HOME` to a JDK 17+ automatically when the
   active Java is older.
2. **Terminal:** `export JAVA_HOME=/path/to/jdk-17` and rerun.
3. **IDE:** set the Gradle JDK / Java Home to JDK 17 (AndroidIDE's toolchain
   installer provides OpenJDK 17), or adjust `org.gradle.java.home` in
   `gradle.properties`.

## Game

- **8x8 grid**, three tray pieces at a time (1–5 cells, no rotation).
  Drag from the tray; the piece floats above your finger; a ghost preview
  shows green (valid) / red (invalid); lines that would complete glow.
- **Clearing:** full rows/columns flash, scale down and burst into particles.
  Multi-line clears and consecutive-clear **combos** multiply the score.
- **Piece generator guarantees** at least one tray piece always fits; when
  nothing fits at all the run ends.
- **Puzzle Mode:** 1000 levels with pre-filled boards and goals (clear N
  lines / break all stones / reach a score in M moves / clear N target
  lines). Levels are built by simulated play and verified by a randomized
  greedy solver, with automatic goal relaxation + a bulletproof fallback.
  Stars (1–3) depend on moves used vs. par. Sequential unlock; milestones
  every 50 levels.
- **Endless Mode:** classic score chase with a saved high score and
  autosave/continue (the save is validated before resume).
- **Special blocks:** stone (only breaks when an adjacent line clears),
  ice (survives one clear, breaks on the second), gold target blocks.
- **Power-ups:** Undo, Shuffle, Hint (highlights the best placement) and
  Bomb (3x3 blast). Earned from level wins, big combos and the daily reward.
  Undo restores the exact board, tray, queue position and score; puzzle
  shuffles rotate the tray without consuming the level's fixed piece queue.
- **Home screen:** Play, Endless, level select with stars, Settings
  (sound/vibration/reset), Daily Reward (local, once per calendar day).

## Architecture

| File | Role |
|---|---|
| `MainActivity.java` | Window, immersive mode, lifecycle, back button |
| `GameView.java` | Choreographer-like draw loop, screens, dialogs, input, effects wiring |
| `Layout.java` | Screen metrics computed on resize only |
| `DrawKit.java` | Cached paints/gradients/icon paths and drawing primitives |
| `Effects.java` | Pooled particles, floating texts, clear/place animations |
| `Board.java` | 8x8 logic: place, line detect, clear rules, serialization |
| `Cell.java` | Packed cell encoding and cell types |
| `Piece.java` | Shape catalogue (`ShapeDef` / `PieceShapes`) + `Piece` |
| `PieceGenerator.java` | Weighted generation with the always-placeable guarantee |
| `GameSession.java` | Run state: score, combo, goals, moves, power-ups, autosave, undo |
| `LevelManager.java` | Deterministic level cache + `Goal` / `LevelDef` |
| `LevelGenerator.java` | Level construction, replay verification, DFS solver |
| `LevelDebug.java` | Optional offline verification of all 1000 levels |
| `ScoreManager.java` | Scoring formulas (shared with the solver) |
| `SoundManager.java` | Synthesized SFX (`Sfx`) + haptics |
| `Prefs.java` | All SharedPreferences persistence (`PowerUps`, `Shop`) |
| `GameCallbacks.java` | Empty-by-default hooks for ads / IAP integration |

## Monetization hooks

`GameView.callbacks` (a `GameCallbacks` instance) exposes
`onGameOver`, `onLevelComplete`, `onLevelFailed`, `onPowerUpUsed`,
`onDailyRewardClaimed`, `onMilestoneReward`, `onGameStarted` — attach ad/IAP
logic in `MainActivity.onCreate` via `gameView.setCallbacks(...)`. The game
itself contains no ad code and never touches the network.
