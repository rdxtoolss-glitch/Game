package com.mobodevs.blockbrain;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class GameView extends View {

    public enum Screen { HOME, LEVELS, SETTINGS, GAME, TUTORIAL }
    public enum Dialog { NONE, PAUSE, GAME_OVER, LEVEL_WIN, LEVEL_FAIL, CONFIRM_RESET, INTRO }

    public static final float OUTCOME_DELAY = 0.45f;

    public static final int BTN_HOME_PLAY = 1;
    public static final int BTN_HOME_ENDLESS = 2;
    public static final int BTN_HOME_LEVELS = 3;
    public static final int BTN_HOME_SETTINGS = 4;
    public static final int BTN_HOME_DAILY = 5;
    public static final int BTN_HOME_SHARE = 6;
    public static final int BTN_LEVELS_BACK = 10;
    public static final int BTN_LEVEL_BASE = 100;
    public static final int BTN_SET_SOUND = 20;
    public static final int BTN_SET_VIBRATE = 21;
    public static final int BTN_SET_RESET = 22;
    public static final int BTN_GAME_PAUSE = 30;
    public static final int BTN_POWER_BASE = 40;
    public static final int BTN_DLG_A = 50;
    public static final int BTN_DLG_B = 51;
    public static final int BTN_DLG_C = 52;
    public static final int BTN_TUT_NEXT = 60;
    public static final int BTN_TUT_SKIP = 61;

    private final Prefs prefs;
    private final SoundManager sound;
    private final Layout layout = new Layout();
    private final DrawKit kit = new DrawKit(layout);
    private final ParticleSystem particles = new ParticleSystem();
    private final FloatingTextSystem floats = new FloatingTextSystem();
    private final ClearFxPool clearFx = new ClearFxPool();
    private final PlacementFxPool placeFx = new PlacementFxPool();

    private GameCallbacks callbacks = new GameCallbacks() { };
    private GameSession session;

    public GameView(Context context) {
        super(context);
        prefs = new Prefs(context);
        sound = new SoundManager(context, prefs);
        session = new GameSession(prefs, callbacks);
        for (int i = 0; i < LevelManager.COUNT; i++) levelLabels[i] = (i + 1) + "";
        refreshDaily();
        maybeShowTutorial();
    }

    public GameCallbacks getCallbacks() {
        return callbacks;
    }

    public void setCallbacks(GameCallbacks v) {
        callbacks = v;
        session.setCallbacks(v);
    }

    public Screen getScreen() {
        return screen;
    }

    public Screen screen = Screen.HOME;
    public Dialog dialog = Dialog.NONE;
    public float screenAnim = 0f;
    private Screen lastScreen = Screen.HOME;
    public float dialogAnim = 0f;
    public float statusBarInsetPx = 0f;
    public Screen introReturnScreen = Screen.HOME;

    public float animTime = 0f;
    private long lastFrameNs = 0L;
    private boolean running = false;

    public int pressedId = -1;
    public final HashMap<Integer, RectF> buttons = new HashMap<>();
    public final RectF tmpRect = new RectF();

    public final RectF retryRect = new RectF();
    public final RectF menuRect = new RectF();
    public final RectF nextRect = new RectF();
    public final RectF startRect = new RectF();
    public final RectF cancelRect = new RectF();
    public final RectF homePlayRect = new RectF();
    public final RectF homeEndlessRect = new RectF();
    public final RectF homeLevelsRect = new RectF();
    public final RectF homeSettingsRect = new RectF();
    public final RectF homeDailyRect = new RectF();
    public final RectF homeShareRect = new RectF();
    public final RectF homeStatsRect = new RectF();
    public final RectF homeCoinRect = new RectF();
    public final RectF homeBestRect = new RectF();

    public String sScore = "0";
    public String sBest = "0";
    public String sMoves = "";
    public String sGoal = "";
    public String sLevel = "";
    private int lastScore = -1;
    private int lastBest = -1;
    private int lastMoves = -2;
    private int lastGoalProg = -1;
    private int lastLevel = -2;

    public boolean dailyAvailable = false;

    public float levelScroll = 0f;
    private float scrollStartY = 0f;
    private float scrollStart = 0f;
    private boolean scrollMoved = false;

    public int dragSlot = -1;
    public float dragX = 0f;
    public float dragY = 0f;
    public float dragTopX = 0f;
    public float dragTopY = 0f;
    public int ghostRow = -1;
    public int ghostCol = -1;
    public boolean ghostValid = false;
    public int ghostLines = 0;
    public final boolean[] wouldRows = new boolean[8];
    public final boolean[] wouldCols = new boolean[8];

    public float shake = 0f;
    public float flash = 0f;
    public float outcomeCheckAt = 0f;
    public float scorePulse = 0f;
    public String comboMsg = "";
    public float comboMsgT = 0f;
    public float revealT = 1f;
    public float trayPopTime = -10f;
    public int lastMoveScore = 0;

    public GameSession.Hint hint;
    public float hintExpiry = 0f;
    public boolean bombMode = false;

    public int winStarsShown = 0;
    public float winStarT = 0f;
    public float winScoreT = 0f;

    public String toastText = "";
    public float toastT = 0f;
    public int tutorialStep = 0;
    public int pendingIntroLevel = -1;
    private LevelDef introDef;
    public boolean milestoneClaimedThisWin = false;
    private boolean progressDirty = true;
    private final RectF tutorialPanelRect = new RectF();
    private final RectF emptyRect = new RectF();

    public final String[] levelLabels = new String[LevelManager.COUNT];
    public String sPlayLabel = "";
    public String sLevelsDone = "";
    private int lastHomeBest = -1;
    private int lastHomeCoins = -1;
    private int lastPlayLevel = -1;

    // ================================================================ lifecycle

    public void resumeGame() {
        if (running) return;
        running = true;
        lastFrameNs = System.nanoTime();
        postInvalidateOnAnimation();
    }

    public void pauseGame() {
        running = false;
        dragSlot = -1;
        if (session.mode == GameSession.MODE_ENDLESS) session.saveEndless();
    }

    public void release() {
        sound.release();
    }

    @Override
    public void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) return;
        layout.computeLayout(w, h, getResources().getDisplayMetrics().density);
        kit.ensureGradients(layout.cell, layout.screenW);
        rebuildButtons();
    }

    @Override
    public WindowInsets dispatchApplyWindowInsets(WindowInsets insets) {
        float top = Build.VERSION.SDK_INT >= 30
            ? insets.getInsets(WindowInsets.Type.systemBars()).top
            : insets.getSystemWindowInsetTop();
        top = Math.max(0f, top);
        if (top != statusBarInsetPx) {
            statusBarInsetPx = top;
            rebuildButtons();
        }
        return insets;
    }

    @Override
    public void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long nowNs = System.nanoTime();
        float dt = (nowNs - lastFrameNs) / 1e9f;
        lastFrameNs = nowNs;
        if (dt < 0f) dt = 0f;
        if (dt > 0.05f) dt = 0.05f;
        animTime += dt;

        update(dt);
        drawFrame(canvas);

        if (running) postInvalidateOnAnimation();
    }

    @Override
    public void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    // ================================================================ update

    private void update(float dt) {
        dialogAnim = dialogAnim + (dialog != Dialog.NONE ? dt * 6f : -dt * 9f);
        dialogAnim = Math.max(0f, Math.min(1f, dialogAnim));

        if (screen != lastScreen) { lastScreen = screen; screenAnim = 0f; }
        screenAnim = screenAnim + dt * 4f;
        screenAnim = Math.max(0f, Math.min(1f, screenAnim));

        if (outcomeCheckAt > 0f && animTime >= outcomeCheckAt) {
            outcomeCheckAt = 0f;
            GameSession.PendingOutcome o = session.consumePendingOutcome();
            if (o != null) openOutcomeDialog(o);
        }

        kit.animMs = SystemClock.uptimeMillis();
        particles.update(dt);
        floats.update(dt);
        clearFx.update(animTime);
        placeFx.update(animTime);

        shake = shake - dt * 34f;
        shake = Math.max(0f, shake);
        flash = flash - dt * 2.6f;
        flash = Math.max(0f, flash);
        scorePulse = scorePulse - dt * 2.4f;
        scorePulse = Math.max(0f, scorePulse);
        if (comboMsgT > 0f) {
            comboMsgT = Math.max(0f, comboMsgT - dt);
            if (comboMsgT == 0f) comboMsg = "";
        }
        if (toastT > 0f) toastT = Math.max(0f, toastT - dt);
        if (screen == Screen.GAME) revealT = Math.max(0f, Math.min(1f, revealT + dt * 2.4f));

        if (hint != null && animTime > hintExpiry) hint = null;

        if (dialog == Dialog.LEVEL_WIN) {
            winStarT += dt;
            winScoreT = Math.min(1f, winScoreT + dt);
            int stars = session.earnedStars();
            if (winStarsShown < stars && winStarT > 0.4f + winStarsShown * 0.45f) {
                winStarsShown++;
                sound.play(Sfx.STAR);
                sound.vibrate(25);
            }
        }

        refreshHudTexts();
        refreshMenuTexts();
    }

    private void refreshHudTexts() {
        int score = session.scoring.getScore();
        if (score != lastScore) { lastScore = score; sScore = score + ""; scorePulse = 1f; }
        int best = session.scoring.getBest();
        if (best != lastBest) { lastBest = best; sBest = best + ""; }
        int moves = session.movesLeft;
        if (moves != lastMoves) {
            lastMoves = moves;
            sMoves = moves < 0 ? "" : "Moves: " + moves;
        }
        int goalProg = session.goalProgressValue();
        int level = session.levelIndex;
        if (goalProg != lastGoalProg || level != lastLevel) {
            lastGoalProg = goalProg;
            lastLevel = level;
            sGoal = session.goalProgressText();
            sLevel = level >= 0 ? "Level " + (level + 1) : "Endless";
        }
    }

    private void refreshMenuTexts() {
        if (prefs.getHighScore() != lastHomeBest || prefs.getCoins() != lastHomeCoins) {
            lastHomeBest = prefs.getHighScore();
            lastHomeCoins = prefs.getCoins();
        }
        if (prefs.getCurrentLevel() != lastPlayLevel) {
            lastPlayLevel = prefs.getCurrentLevel();
            sPlayLabel = "Play  •  Level " + (prefs.getCurrentLevel() + 1);
        }
        if (progressDirty) {
            progressDirty = false;
            int done = 0;
            for (int i = 0; i < LevelManager.COUNT; i++) {
                if (prefs.getStars(i) > 0) done++;
            }
            sLevelsDone = done + " / " + LevelManager.COUNT + " completed";
        }
    }

    // ================================================================ input

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        if (event.getPointerCount() > 1) return true;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) performClick();
        if (dialog != Dialog.NONE) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pressedId = hitButton(x, y);
                kit.rippleStartMs = SystemClock.uptimeMillis();
            } else if (action == MotionEvent.ACTION_UP) {
                int id = pressedId;
                pressedId = -1;
                if (id >= GameView.BTN_DLG_A && id <= GameView.BTN_DLG_C && buttons.containsKey(id) && buttons.get(id).contains(x, y)) {
                    onDialogButton(id);
                }
            } else if (action == MotionEvent.ACTION_CANCEL) {
                pressedId = -1;
            }
            return true;
        }
        boolean handled;
        if (screen == Screen.GAME) handled = touchGame(event, x, y);
        else if (screen == Screen.LEVELS) handled = touchLevels(event, x, y);
        else handled = touchButtons(event, x, y);
        return handled;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private int hitButton(float x, float y) {
        for (Map.Entry<Integer, RectF> e : buttons.entrySet()) {
            if (e.getValue().contains(x, y)) return e.getKey();
        }
        return -1;
    }

    private boolean touchButtons(MotionEvent event, float x, float y) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pressedId = hitButton(x, y);
            kit.rippleStartMs = SystemClock.uptimeMillis();
        } else if (action == MotionEvent.ACTION_UP) {
            int id = pressedId;
            pressedId = -1;
            if (id >= 0 && buttons.containsKey(id) && buttons.get(id).contains(x, y)) onButton(id);
        } else if (action == MotionEvent.ACTION_CANCEL) {
            pressedId = -1;
        }
        return true;
    }

    private boolean touchGame(MotionEvent event, float x, float y) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pressedId = hitButton(x, y);
            kit.rippleStartMs = SystemClock.uptimeMillis();
            if (pressedId >= 0) return true;
            gameDown(x, y);
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (dragSlot >= 0) { dragX = x; dragY = y; updateDrag(); }
        } else if (action == MotionEvent.ACTION_UP) {
            if (dragSlot >= 0) dropDraggedPiece();
            else {
                int id = pressedId;
                pressedId = -1;
                if (id >= 0 && buttons.containsKey(id) && buttons.get(id).contains(x, y)) {
                    if (id == GameView.BTN_GAME_PAUSE) { sound.play(Sfx.TAP); openDialog(Dialog.PAUSE); }
                    else if (id >= GameView.BTN_POWER_BASE) tryPowerUp(id - GameView.BTN_POWER_BASE);
                }
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            pressedId = -1;
            if (dragSlot >= 0) { dragSlot = -1; ghostRow = -1; ghostCol = -1; ghostValid = false; ghostLines = 0; }
        }
        return true;
    }

    private void gameDown(float x, float y) {
        if (session.getState() != GameSession.STATE_PLAYING) return;
        if (session.getPendingOutcomeNow() != null) return;
        if (bombMode) {
            int col = (int) ((x - layout.board.left) / layout.cell);
            int row = (int) ((y - layout.board.top) / layout.cell);
            if (row >= 0 && row < 8 && col >= 0 && col < 8) explodeBomb(row, col);
            else { bombMode = false; toast("Bomb cancelled"); }
            return;
        }
        for (int i = 0; i < 3; i++) {
            if (session.getPieceAt(i) != null && layout.slots[i].contains(x, y)) {
                dragSlot = i;
                dragX = x;
                dragY = y;
                hint = null;
                sound.play(Sfx.PICKUP);
                sound.vibrate(15);
                updateDrag();
                return;
            }
        }
    }

    private void updateDrag() {
        Piece piece = session.getPieceAt(dragSlot);
        if (piece == null) { dragSlot = -1; return; }
        float cell = layout.cell;
        int[] shape = piece.shape.cells;
        dragTopX = dragX - piece.shape.cols * cell / 2f;
        dragTopY = dragY - piece.shape.rows * cell - 24f * layout.dp;
        int col = (int) Math.round((dragTopX - layout.board.left) / cell);
        int row = (int) Math.round((dragTopY - layout.board.top) / cell);
        ghostCol = col;
        ghostRow = row;
        ghostValid = session.board.canPlace(piece, row, col);
        ghostLines = ghostValid ? session.board.wouldClearLines(piece, row, col, wouldRows, wouldCols) : 0;
    }

    private void dropDraggedPiece() {
        if (session.getPendingOutcomeNow() != null) {
            dragSlot = -1;
            ghostRow = -1;
            ghostCol = -1;
            ghostValid = false;
            ghostLines = 0;
            return;
        }
        Piece piece = session.getPieceAt(dragSlot);
        if (piece == null) { dragSlot = -1; return; }
        int slot = dragSlot;
        int row = ghostRow;
        int col = ghostCol;
        boolean onBoard = row >= 0 && row < 8 && col >= 0 && col < 8;

        if (onBoard && ghostValid) {
            GameSession.MoveResult res = session.place(slot, row, col);
            if (res != null) handleMoveResult(res, piece, row, col);
        } else if (onBoard) {
            sound.play(Sfx.INVALID);
            sound.vibrate(20);
            trayPopTime = animTime;
        }
        dragSlot = -1;
        ghostRow = -1;
        ghostCol = -1;
        ghostValid = false;
        ghostLines = 0;
    }

    private void handleMoveResult(GameSession.MoveResult res, Piece piece, int row, int col) {
        sound.play(Sfx.PLACE);
        sound.vibrate(18);
        placeFx.add(piece, row, col, animTime);
        lastMoveScore = res.scoreGained;
        scorePulse = 1f;

        if (res.lines > 0) {
            Board.ClearResult clr = session.board.lastClear;
            clearFx.add(clr, animTime);
            for (int i = 0; i < clr.preCount; i++) {
                if (!clr.preVanish[i]) continue;
                float cx = layout.board.left + (clr.preC[i] + 0.5f) * layout.cell;
                float cy = layout.board.top + (clr.preR[i] + 0.5f) * layout.cell;
                int color = clr.preColor[i] < 0 ? 0xFF8A93A8 : DrawKit.PALETTE[clr.preColor[i]];
                particles.burst(cx, cy, color, 4, 240f, 130f);
            }
            flash = Math.min(0.6f, 0.25f + 0.12f * res.lines);
            if (res.lines >= 3) shake = 5f + 3f * res.lines;
            int intensity = Math.min(3, (Math.min(res.lines, 4) - 1) + Math.min(4, res.combo));
            sound.play(Sfx.CLEAR, intensity);
            sound.vibrate(Math.min(90L, 35L + 10L * res.combo));
            if (res.stonesBroken > 0) sound.play(Sfx.STONE);
            if (res.iceBreaks > 0) sound.play(Sfx.ICE);
            float fxR = clr.preCount > 0 ? clr.preR[0] : 0;
            float fxC = clr.preCount > 0 ? clr.preC[0] : 0;
            floats.spawn("+" + res.scoreGained, layout.board.left + (fxC + 0.5f) * layout.cell, layout.board.top + (fxR + 0.5f) * layout.cell, 0xFFFFD23F, 22f * layout.dp, 0.9f);
            if (res.combo >= 2) { comboMsg = "COMBO x" + res.combo + "!"; comboMsgT = 1.2f; }
        }

        if (res.powerUpAwarded >= 0) {
            floats.spawn("+1 " + PowerUps.NAMES[res.powerUpAwarded], layout.powerRow.centerX(), layout.powerRow.centerY(), 0xFF35D98E, 16f * layout.dp, 0.9f);
            sound.play(Sfx.POWERUP);
        }

        if (res.refilled) trayPopTime = animTime;

        outcomeCheckAt = animTime + GameView.OUTCOME_DELAY;
    }

    private void openOutcomeDialog(GameSession.PendingOutcome o) {
        if (o.state == GameSession.STATE_WON) {
            sound.play(Sfx.WIN);
            sound.vibrate(60);
            particles.confetti(layout.board.centerX(), layout.board.top + 20f * layout.dp, DrawKit.PALETTE, 90);
            milestoneClaimedThisWin = session.claimMilestone() > 0;
            progressDirty = true;
            winStarsShown = 0;
            winStarT = 0f;
            winScoreT = 0f;
            openDialog(Dialog.LEVEL_WIN);
        } else if (o.state == GameSession.STATE_GAME_OVER) {
            sound.play(Sfx.GAME_OVER);
            callbacks.onGameOver(GameSession.MODE_ENDLESS, session.scoring.getScore());
            openDialog(Dialog.GAME_OVER);
        } else if (o.state == GameSession.STATE_LEVEL_FAILED) {
            sound.play(Sfx.GAME_OVER);
            callbacks.onLevelFailed(session.levelIndex);
            openDialog(Dialog.LEVEL_FAIL);
        }
    }

    private void tryPowerUp(int type) {
        if (session.getState() != GameSession.STATE_PLAYING) return;
        if (session.getPendingOutcomeNow() != null) return;
        sound.play(Sfx.TAP);
        if (type == PowerUps.UNDO) {
            if (prefs.getPowerUp(type) <= 0) { toast("No Undo left"); sound.play(Sfx.INVALID); return; }
            if (!session.canUndo()) { toast("Nothing to undo"); sound.play(Sfx.INVALID); return; }
            session.doUndo();
            toast("Move undone");
        } else if (type == PowerUps.SHUFFLE) {
            if (prefs.getPowerUp(type) <= 0) { toast("No Shuffle left"); sound.play(Sfx.INVALID); return; }
            if (session.doShuffle()) { trayPopTime = animTime; toast("Pieces shuffled"); }
            else toast("Cannot shuffle now");
        } else if (type == PowerUps.HINT) {
            if (prefs.getPowerUp(type) <= 0) { toast("No Hints left"); sound.play(Sfx.INVALID); return; }
            GameSession.Hint h = session.computeHint();
            if (h == null) { toast("No placement found"); sound.play(Sfx.INVALID); }
            else { hint = h; hintExpiry = animTime + 4f; toast("Try this spot!"); }
        } else if (type == PowerUps.BOMB) {
            if (prefs.getPowerUp(type) <= 0) { toast("No Bombs left"); sound.play(Sfx.INVALID); return; }
            bombMode = !bombMode;
            toast(bombMode ? "Tap a tile to blast" : "Bomb cancelled");
        }
    }

    private void explodeBomb(int row, int col) {
        int destroyed = session.doBomb(row, col);
        bombMode = false;
        if (destroyed <= 0) {
            toast("Nothing to blast there");
            sound.play(Sfx.INVALID);
            return;
        }
        sound.play(Sfx.BOMB);
        sound.vibrate(60);
        flash = 0.7f;
        shake = 14f;
        float cx = layout.board.left + (col + 0.5f) * layout.cell;
        float cy = layout.board.top + (row + 0.5f) * layout.cell;
        particles.burst(cx, cy, 0xFFFFD23F, 30, 420f, 200f);
        particles.burst(cx, cy, 0xFFFF8A1C, 20, 300f, 160f);
        floats.spawn("BOOM!", cx, cy - layout.cell, 0xFFFF8A1C, 20f * layout.dp, 0.9f);
        if (session.getPendingOutcomeNow() != null) outcomeCheckAt = animTime + GameView.OUTCOME_DELAY;
    }

    public void shareGame() {
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(android.content.Intent.EXTRA_TEXT, "Block Brain - drag, drop, clear! A fresh block puzzle game.");
            getContext().startActivity(android.content.Intent.createChooser(intent, null));
        } catch (Throwable e) {
        }
    }

    public void openTutorial() {
        screen = Screen.TUTORIAL;
        dialog = Dialog.NONE;
        tutorialStep = 0;
        rebuildButtons();
    }

    public void maybeShowTutorial() {
        if (!prefs.getTutorialDone()) openTutorial();
    }

    // ================================================================ navigation

    public void goHome() {
        screen = Screen.HOME;
        dialog = Dialog.NONE;
        bombMode = false;
        dragSlot = -1;
        refreshDaily();
        rebuildButtons();
    }

    public void openLevels() {
        screen = Screen.LEVELS;
        dialog = Dialog.NONE;
        levelScroll = 0f;
        progressDirty = true;
        rebuildButtons();
    }

    public void openSettings() {
        screen = Screen.SETTINGS;
        dialog = Dialog.NONE;
        rebuildButtons();
    }

    public void startPuzzle(int index) {
        screen = Screen.GAME;
        dialog = Dialog.NONE;
        sound.play(Sfx.START);
        session.startPuzzle(index);
        resetGameVisuals();
    }

    private void openLevelIntro(int level, Screen returnScreen) {
        pendingIntroLevel = level;
        introDef = LevelManager.level(level);
        introReturnScreen = returnScreen;
        openDialog(Dialog.INTRO);
    }

    private void cancelLevelIntro() {
        closeDialog();
        if (introReturnScreen == Screen.LEVELS) openLevels(); else goHome();
    }

    public void startEndless(boolean resume) {
        screen = Screen.GAME;
        dialog = Dialog.NONE;
        session.startEndless(resume);
        resetGameVisuals();
    }

    private void resetGameVisuals() {
        revealT = 0f;
        trayPopTime = animTime;
        hint = null;
        bombMode = false;
        dragSlot = -1;
        ghostRow = -1;
        ghostCol = -1;
        ghostValid = false;
        ghostLines = 0;
        shake = 0f;
        flash = 0f;
        comboMsgT = 0f;
        comboMsg = "";
        outcomeCheckAt = 0f;
        milestoneClaimedThisWin = false;
        scorePulse = 0f;
        particles.clear();
        floats.clear();
        clearFx.clear();
        placeFx.clear();
        rebuildButtons();
    }

    public boolean handleBack() {
        if (dialog != Dialog.NONE) {
            if (dialog == Dialog.INTRO) cancelLevelIntro();
            else if (dialog == Dialog.PAUSE || dialog == Dialog.CONFIRM_RESET) closeDialog();
            else if (dialog == Dialog.GAME_OVER || dialog == Dialog.LEVEL_WIN || dialog == Dialog.LEVEL_FAIL) goHome();
            else closeDialog();
            return true;
        }
        if (screen == Screen.TUTORIAL) { screen = Screen.HOME; return true; }
        if (screen == Screen.GAME) {
            if (bombMode) { bombMode = false; return true; }
            openDialog(Dialog.PAUSE);
            return true;
        }
        if (screen == Screen.LEVELS || screen == Screen.SETTINGS) { sound.play(Sfx.TAP); goHome(); return true; }
        return false;
    }

    // ================================================================ dialogs

    public int dialogHeightDp() {
        if (dialog == Dialog.INTRO) return 290;
        if (dialog == Dialog.PAUSE) return 360;
        if (dialog == Dialog.GAME_OVER) return 310;
        if (dialog == Dialog.LEVEL_WIN) return 400;
        if (dialog == Dialog.LEVEL_FAIL) return 220;
        if (dialog == Dialog.CONFIRM_RESET) return 290;
        return 0;
    }

    public void computeDialogLayout() {
        float d = layout.dp;
        float margin = 18f * d;
        float btnH = 56f * d;
        float gap = 16f * d;
        if (dialog == Dialog.INTRO) {
            placeIntroButtons(margin, btnH, gap);
            float avail = Math.max(0f, layout.screenH - 2f * margin);
            for (int i = 0; i < 8 && cancelRect.bottom > avail; i++) {
                btnH *= 0.9f;
                placeIntroButtons(margin, btnH, gap);
            }
        } else {
            float h = dialogHeightDp() * d;
            for (int i = 0; i < 8; i++) {
                RectF panel = layout.dialogPanel;
                float top = (layout.screenH - h) / 2f;
                panel.set(panel.left, top, panel.right, top + h);
                float left = panel.left + margin;
                float right = panel.right - margin;
                retryRect.set(left, panel.bottom - margin - btnH, right, panel.bottom - margin);
                menuRect.set(left, retryRect.top - gap - btnH, right, retryRect.top - gap);
                nextRect.set(left, menuRect.top - gap - btnH, right, menuRect.top - gap);
                if (Math.max(retryRect.bottom, nextRect.bottom) <= layout.screenH) break;
                h = Math.max(margin * 2f, h * 0.9f);
            }
        }
    }

    private void placeIntroButtons(float margin, float btnH, float gap) {
        RectF panel = layout.dialogPanel;
        float d = layout.dp;
        float h = dialogHeightDp() * d;
        float top = (layout.screenH - h) / 2f;
        panel.set(panel.left, top, panel.right, top + h);
        float left = panel.left + margin;
        float right = panel.right - margin;
        // Start (primary) sits ABOVE Cancel (secondary).
        startRect.set(left, panel.top + 136f * d, right, panel.top + 136f * d + btnH);
        cancelRect.set(left, startRect.bottom + gap, right, startRect.bottom + gap + btnH);
    }

    public void openDialog(Dialog d) {
        dialog = d;
        dialogAnim = 0f;
        rebuildButtons();
    }

    public void closeDialog() {
        dialog = Dialog.NONE;
        rebuildButtons();
    }

    private void onDialogButton(int id) {
        sound.play(Sfx.TAP);
        if (dialog == Dialog.INTRO) {
            if (id == GameView.BTN_DLG_A) {
                int lvl = pendingIntroLevel;
                closeDialog();
                startPuzzle(lvl);
            } else if (id == GameView.BTN_DLG_B) {
                cancelLevelIntro();
            }
        } else if (dialog == Dialog.PAUSE) {
            if (id == GameView.BTN_DLG_A) closeDialog();
            else if (id == GameView.BTN_DLG_B) restartAttempt();
            else if (id == GameView.BTN_DLG_C) goHome();
        } else if (dialog == Dialog.GAME_OVER) {
            if (id == GameView.BTN_DLG_A) { session.clearEndlessSave(); restartAttempt(); }
            else if (id == GameView.BTN_DLG_B) goHome();
        } else if (dialog == Dialog.LEVEL_WIN) {
            if (id == GameView.BTN_DLG_A) {
                int next = session.levelIndex + 1;
                if (next < LevelManager.COUNT) openLevelIntro(next, Screen.LEVELS);
                else { toast("All levels complete!"); goHome(); }
            } else if (id == GameView.BTN_DLG_B) restartAttempt();
            else if (id == GameView.BTN_DLG_C) goHome();
        } else if (dialog == Dialog.LEVEL_FAIL) {
            if (id == GameView.BTN_DLG_A) retryLevel();
            else if (id == GameView.BTN_DLG_B) goHome();
        } else if (dialog == Dialog.CONFIRM_RESET) {
            if (id == GameView.BTN_DLG_A) {
                prefs.resetProgress();
                refreshDaily();
                session.clearEndlessSave();
                progressDirty = true;
                toast("Progress reset");
                goHome();
            } else if (id == GameView.BTN_DLG_B) closeDialog();
        }
    }

    private void restartAttempt() {
        closeDialog();
        session.restart();
        resetGameVisuals();
    }

    private void retryLevel() {
        restartAttempt();
    }

    // ================================================================ buttons

    private void onButton(int id) {
        sound.play(Sfx.TAP);
        if (id == GameView.BTN_HOME_PLAY) { openLevelIntro(prefs.getCurrentLevel(), Screen.HOME); } else if (id == GameView.BTN_HOME_ENDLESS) startEndless(session.hasEndlessSave());
        else if (id == GameView.BTN_HOME_LEVELS) openLevels();
        else if (id == GameView.BTN_HOME_SETTINGS) openSettings();
        else if (id == GameView.BTN_LEVELS_BACK) goHome();
        else if (id == GameView.BTN_HOME_DAILY) claimDaily();
        else if (id == GameView.BTN_HOME_SHARE) shareGame();
        else if (id == GameView.BTN_SET_SOUND) {
            prefs.setSoundOn(!prefs.getSoundOn());
            if (prefs.getSoundOn()) sound.play(Sfx.TAP);
        } else if (id == GameView.BTN_SET_VIBRATE) {
            prefs.setVibrateOn(!prefs.getVibrateOn());
            if (prefs.getVibrateOn()) sound.vibrate(30);
        } else if (id == GameView.BTN_SET_RESET) openDialog(Dialog.CONFIRM_RESET);
        else if (id == GameView.BTN_TUT_NEXT) {
            tutorialStep = (tutorialStep + 1) % 3;
            if (tutorialStep == 0) { prefs.setTutorialDone(true); goHome(); }
        } else if (id == GameView.BTN_TUT_SKIP) {
            prefs.setTutorialDone(true);
            goHome();
        }
    }

    private void claimDaily() {
        if (!dailyAvailable) { toast("Come back tomorrow!"); return; }
        prefs.setDailyLast(todayString());
        prefs.setCoins(prefs.getCoins() + 50);
        for (int t = 0; t < PowerUps.COUNT; t++) prefs.addPowerUp(t, 1);
        dailyAvailable = false;
        sound.play(Sfx.DAILY);
        sound.vibrate(40);
        RectF rect = buttons.containsKey(GameView.BTN_HOME_DAILY) ? buttons.get(GameView.BTN_HOME_DAILY) : tmpRect;
        floats.spawn("+50 coins", rect.centerX(), rect.centerY(), 0xFFFFC53D, 18f * layout.dp, 0.9f);
        callbacks.onDailyRewardClaimed();
        rebuildButtons();
    }

    private void refreshDaily() {
        String last = prefs.getDailyLast();
        dailyAvailable = last == null || !last.equals(todayString());
    }

    private String todayString() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    public void toast(String msg) {
        toastText = msg;
        toastT = 1.6f;
    }

    public void computeHomeLayout(float width, float height) {
        float avail = Math.max(0f, height - statusBarInsetPx);
        placeHomeButtons(width, 1f);
        float s = 1f;
        for (int i = 0; i < 10 && homeShareRect.bottom > avail; i++) {
            s = Math.max(0.15f, s * 0.75f);
            placeHomeButtons(width, s);
        }
    }

    private void placeHomeButtons(float width, float s) {
        float d = layout.dp;
        float marginX = 24f * d;
        float contentW = Math.max(0f, width - marginX * 2f);

        float gapTitleStats = 24f * d;
        float statsH = 30f * d * s;
        float gapStatsPlay = 16f * d * s;
        float playH = 62f * d * s;
        float gapPlayEndless = 16f * d * s;
        float endlessH = 54f * d * s;
        float gapEndlessRow = 14f * d * s;
        float rowH = 54f * d * s;
        float gapRowDaily = 14f * d * s;
        float dailyH = 48f * d * s;
        float gapDailyShare = 12f * d * s;
        float shareH = 48f * d * s;
        float titleH = 150f * d * s;

        float titleTop = statusBarInsetPx + 12f * d;
        float statsTop = titleTop + titleH + gapTitleStats;
        float statsBottom = statsTop + statsH;

        float playTop = statsBottom + gapStatsPlay;
        layout.homeTitle.set(marginX, titleTop, marginX + contentW, titleTop + titleH);
        homeStatsRect.set(marginX, statsTop, marginX + contentW, statsBottom);

        homePlayRect.set(marginX, playTop, marginX + contentW, playTop + playH);
        float endlessTop = playTop + playH + gapPlayEndless;
        homeEndlessRect.set(marginX, endlessTop, marginX + contentW, endlessTop + endlessH);
        float rowTop = endlessTop + endlessH + gapEndlessRow;
        float half = (contentW - gapEndlessRow) / 2f;
        homeLevelsRect.set(marginX, rowTop, marginX + half, rowTop + rowH);
        homeSettingsRect.set(marginX + half + gapEndlessRow, rowTop, marginX + contentW, rowTop + rowH);
        float dailyTop = rowTop + rowH + gapRowDaily;
        homeDailyRect.set(marginX, dailyTop, marginX + contentW, dailyTop + dailyH);
        float shareTop = dailyTop + dailyH + gapDailyShare;
        homeShareRect.set(marginX, shareTop, marginX + contentW, shareTop + shareH);

        float chipGap = 10f * d;
        float coinW = (contentW - chipGap) / 2f;
        homeCoinRect.set(marginX, statsTop, marginX + coinW, statsBottom);
        homeBestRect.set(marginX + coinW + chipGap, statsTop, marginX + contentW, statsBottom);
    }

    public void rebuildButtons() {
        buttons.clear();
        float d = layout.dp;
        if (screen == Screen.HOME) {
            computeHomeLayout(layout.screenW, layout.screenH);
            buttons.put(GameView.BTN_HOME_PLAY, homePlayRect);
            buttons.put(GameView.BTN_HOME_ENDLESS, homeEndlessRect);
            buttons.put(GameView.BTN_HOME_LEVELS, homeLevelsRect);
            buttons.put(GameView.BTN_HOME_SETTINGS, homeSettingsRect);
            buttons.put(GameView.BTN_HOME_DAILY, homeDailyRect);
            buttons.put(GameView.BTN_HOME_SHARE, homeShareRect);
        } else if (screen == Screen.LEVELS) {
            buttons.put(GameView.BTN_LEVELS_BACK, new RectF(12 * d, 10 * d, 12 * d + 44 * d, 54 * d));
        } else if (screen == Screen.SETTINGS) {
            buttons.put(GameView.BTN_LEVELS_BACK, new RectF(12 * d, 10 * d, 12 * d + 44 * d, 54 * d));
            float y = layout.settingsRows.top;
            buttons.put(GameView.BTN_SET_SOUND, new RectF(24 * d, y, layout.screenW - 24 * d, y + 56 * d)); y += 68 * d;
            buttons.put(GameView.BTN_SET_VIBRATE, new RectF(24 * d, y, layout.screenW - 24 * d, y + 56 * d)); y += 80 * d;
            buttons.put(GameView.BTN_SET_RESET, new RectF(60 * d, y, layout.screenW - 60 * d, y + 52 * d));
        } else if (screen == Screen.TUTORIAL) {
            buttons.put(GameView.BTN_TUT_SKIP, new RectF(layout.screenW - 56 * d, 10 * d, layout.screenW - 12 * d, 54 * d));
            buttons.put(GameView.BTN_TUT_NEXT, new RectF(layout.screenW / 2f - 70 * d, layout.screenH - 100 * d, layout.screenW / 2f + 70 * d, layout.screenH - 50 * d));
        } else if (screen == Screen.GAME) {
            buttons.put(GameView.BTN_GAME_PAUSE, layout.pauseBtn);
            for (int t = 0; t < PowerUps.COUNT; t++) {
                RectF rect = new RectF();
                layout.powerRect(t, rect);
                buttons.put(GameView.BTN_POWER_BASE + t, rect);
            }
        }
        if (dialog != Dialog.NONE) { computeDialogLayout(); addDialogButtons(); }
    }

    private void addDialogButtons() {
        if (dialog == Dialog.INTRO) { buttons.put(GameView.BTN_DLG_A, startRect); buttons.put(GameView.BTN_DLG_B, cancelRect); }
        else if (dialog == Dialog.PAUSE) { buttons.put(GameView.BTN_DLG_A, retryRect); buttons.put(GameView.BTN_DLG_B, menuRect); buttons.put(GameView.BTN_DLG_C, nextRect); }
        else if (dialog == Dialog.GAME_OVER) { buttons.put(GameView.BTN_DLG_A, retryRect); buttons.put(GameView.BTN_DLG_B, menuRect); }
        else if (dialog == Dialog.LEVEL_WIN) { buttons.put(GameView.BTN_DLG_A, retryRect); buttons.put(GameView.BTN_DLG_B, menuRect); buttons.put(GameView.BTN_DLG_C, nextRect); }
        else if (dialog == Dialog.LEVEL_FAIL) { buttons.put(GameView.BTN_DLG_A, retryRect); buttons.put(GameView.BTN_DLG_B, menuRect); }
        else if (dialog == Dialog.CONFIRM_RESET) { buttons.put(GameView.BTN_DLG_A, retryRect); buttons.put(GameView.BTN_DLG_B, menuRect); }
    }

    private boolean touchLevels(MotionEvent event, float x, float y) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            scrollStartY = y;
            scrollStart = levelScroll;
            scrollMoved = false;
            pressedId = hitButton(x, y);
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!scrollMoved && Math.abs(y - scrollStartY) > 8f * layout.dp) scrollMoved = true;
            if (scrollMoved) {
                float max = layout.levelContentHeight(LevelManager.COUNT) - (layout.levelGrid.height() - 16 * layout.dp);
                max = Math.max(0f, max);
                levelScroll = scrollStart - (y - scrollStartY);
                levelScroll = Math.max(0f, Math.min(max, levelScroll));
            }
        } else if (action == MotionEvent.ACTION_UP) {
            pressedId = -1;
            if (!scrollMoved) {
                if (buttons.containsKey(GameView.BTN_LEVELS_BACK) && buttons.get(GameView.BTN_LEVELS_BACK).contains(x, y)) {
                    sound.play(Sfx.TAP);
                    goHome();
                } else {
                int lvl = levelAt(x, y);
                if (lvl >= 0) {
                    if (lvl <= prefs.getUnlockedLevel()) { sound.play(Sfx.TAP); openLevelIntro(lvl, Screen.LEVELS); }
                    else { sound.play(Sfx.INVALID); toast("Level locked"); }
                }
                }
            }
        } else if (action == MotionEvent.ACTION_CANCEL) { pressedId = -1; }
        return true;
    }

    public int levelAt(float x, float y) {
        for (int i = 0; i < LevelManager.COUNT; i++) {
            layout.levelRect(i, levelScroll, tmpRect);
            if (tmpRect.contains(x, y)) return i;
        }
        return -1;
    }

    // ================================================================== render

    private void drawFrame(Canvas c) {
        float t = screenAnim;
        if (t < 1f) {
            float e = 1f - t;
            float sx = 60f * e;
            float sy = 40f * e;
            float sc = 0.96f + 0.04f * t;
            c.save();
            c.translate(sx, sy);
            c.scale(sc, sc, layout.screenW / 2f, layout.screenH / 2f);
            drawFrameInner(c);
            c.restore();
        } else {
            drawFrameInner(c);
        }
    }

    private void drawFrameInner(Canvas c) {
        kit.drawBackground(c);
        if (screen == Screen.HOME) drawHome(c);
        else if (screen == Screen.LEVELS) drawLevels(c);
        else if (screen == Screen.SETTINGS) drawSettings(c);
        else if (screen == Screen.GAME) drawGame(c);
        else drawTutorial(c);
        drawDialog(c);
        drawToast(c);
        if (flash > 0f) {
            kit.fillPaint.setShader(null);
            kit.fillPaint.setColor(Color.WHITE);
            kit.fillPaint.setAlpha((int) (flash * 130));
            c.drawRect(0f, 0f, layout.screenW, layout.screenH, kit.fillPaint);
            kit.fillPaint.setAlpha(255);
        }
    }

    private void drawHomeStats(Canvas c) {
        float d = layout.dp;
        kit.fillPaint.setShader(null);
        kit.fillPaint.setColor(0xB32A3560);
        RectF bar = homeStatsRect;
        if (bar.width() > 0f && bar.height() > 0f) {
            float br = bar.height() / 2f;
            c.drawRoundRect(bar, br, br, kit.fillPaint);
        }
        RectF coin = homeCoinRect;
        if (coin.width() > 0f) {
            float cr = coin.height() / 2f;
            c.drawRoundRect(coin, cr, cr, kit.fillPaint);
            kit.coinIcon(c, coin.left + 11f * d, coin.centerY(), 9f * d, 0xFFFFD23F);
            drawHomeStatText(c, prefs.getCoins() + "", coin.left + 24f * d, coin.centerY(), coin.right - coin.left - 24f * d, 13f * d, Color.WHITE);
        }
        RectF best = homeBestRect;
        if (best.width() > 0f) {
            float br = best.height() / 2f;
            c.drawRoundRect(best, br, br, kit.fillPaint);
            kit.trophyIcon(c, best.left + 11f * d, best.centerY(), 9f * d, 0xFFFFC53D);
            drawHomeStatText(c, prefs.getHighScore() + "", best.left + 24f * d, best.centerY(), best.right - best.left - 24f * d, 13f * d, 0xFFFFC53D);
        }
        kit.fillPaint.setAlpha(255);
    }

    private void drawHomeStatText(Canvas c, String text, float x, float y, float maxWidth, float sizePx, int color) {
        kit.textPaint.setTextSize(sizePx);
        kit.textPaint.setColor(color);
        kit.textPaint.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = kit.textPaint.getFontMetrics();
        float baseline = y - (fm.ascent + fm.descent) / 2f;
        c.drawText(text, x, baseline, kit.textPaint);
    }

    private void drawHome(Canvas c) {
        float d = layout.dp;
        float cx = layout.screenW / 2f;
        float g1x = layout.screenW * 0.25f + (float) Math.sin(animTime * 0.6f) * layout.screenW * 0.08f;
        float g1y = layout.screenH * 0.25f + (float) Math.cos(animTime * 0.8f) * layout.screenH * 0.1f;
        kit.fillPaint.setShader(null);
        kit.fillPaint.setColor(0xFF3D8BFF);
        kit.fillPaint.setAlpha(46);
        c.drawCircle(g1x, g1y, layout.screenW * 0.4f, kit.fillPaint);
        kit.fillPaint.setColor(0xFFB36BF7);
        kit.fillPaint.setAlpha(40);
        float g2y = layout.screenH * 0.55f + (float) Math.sin(animTime * 0.5f) * 40f;
        c.drawCircle(layout.screenW * 0.85f, g2y, layout.screenW * 0.35f, kit.fillPaint);
        kit.fillPaint.setAlpha(255);
        kit.textCentered(c, "BLOCK", cx, layout.homeTitle.top + 44 * d, 52 * d, Color.WHITE, true);
        kit.textCentered(c, "BRAIN", cx, layout.homeTitle.top + 44 * d + 54 * d, 52 * d, 0xFFFFC53D, true);
        kit.textCentered(c, "Drag • Drop • Clear", cx, layout.homeTitle.top + 44 * d + 92 * d, 14 * d, 0xFF8A93B8, false);
        drawHomeStats(c);
        for (Map.Entry<Integer, RectF> e : buttons.entrySet()) {
            int id = e.getKey();
            RectF rect = e.getValue();
            boolean pressed = pressedId == id;
            if (id == GameView.BTN_HOME_SHARE) kit.button(c, rect, "Share", DrawKit.STYLE_SECOND, pressed, true, id);
            else if (id == GameView.BTN_HOME_PLAY) kit.button(c, rect, sPlayLabel, DrawKit.STYLE_PRIMARY, pressed, true, id);
            else if (id == GameView.BTN_HOME_ENDLESS) kit.button(c, rect, session.hasEndlessSave() ? "Endless  •  Continue" : "Endless", DrawKit.STYLE_SECOND, pressed, true, id);
            else if (id == GameView.BTN_HOME_LEVELS) kit.button(c, rect, "Levels", DrawKit.STYLE_SECOND, pressed, true, id);
            else if (id == GameView.BTN_HOME_SETTINGS) kit.button(c, rect, "Settings", DrawKit.STYLE_SECOND, pressed, true, id);
            else if (id == GameView.BTN_HOME_DAILY) {
                kit.button(c, rect, dailyAvailable ? "Daily Reward  •  Claim!" : "Daily Reward  •  Claimed", DrawKit.STYLE_GOLD, pressed, dailyAvailable, id);
                if (dailyAvailable) {
                    float pulse = 0.5f + 0.5f * (float) Math.sin(animTime * 4f);
                    kit.panelStroke(c, rect, rect.height() / 2.2f, 0xFFFFC53D, (1.5f + pulse * 2f) * d);
                }
            }
        }
    }

    private void drawLevels(Canvas c) {
        float d = layout.dp;
        kit.textCentered(c, "Levels", layout.screenW / 2f, 42 * d, 26 * d, Color.WHITE, true);
        RectF back = buttons.containsKey(GameView.BTN_LEVELS_BACK) ? buttons.get(GameView.BTN_LEVELS_BACK) : null;
        if (back != null) {
            kit.panel(c, back, back.height() / 2f, pressedId == GameView.BTN_LEVELS_BACK ? 0xFF242C4C : 0xFF1B2240);
            c.save();
            c.rotate(180f, back.centerX(), back.centerY());
            kit.playIcon(c, back.centerX(), back.centerY(), back.height() * 0.5f, Color.WHITE);
            c.restore();
        }
        kit.textCentered(c, sLevelsDone, layout.screenW / 2f, layout.levelGrid.top + 20 * d, 13 * d, 0xFF8A93B8, false);
        int saveCount = c.save();
        c.clipRect(layout.levelGrid);
        c.translate(0f, -levelScroll);
        RectF cellRect = tmpRect;
        for (int i = 0; i < LevelManager.COUNT; i++) {
            layout.levelRect(i, 0f, cellRect);
            if (cellRect.bottom < layout.levelGrid.top - 40 * d || cellRect.top > layout.levelGrid.bottom + 40 * d) continue;
            boolean unlocked = i <= prefs.getUnlockedLevel();
            int stars = prefs.getStars(i);
            float radius = 8 * d;
            if (unlocked) {
                kit.fillPaint.setShader(null);
                kit.fillPaint.setColor(stars > 0 ? 0xFF27407A : 0xFF1E2A52);
                c.drawRoundRect(cellRect, radius, radius, kit.fillPaint);
                kit.panelStroke(c, cellRect, radius, stars > 0 ? 0xFFB36BFF : 0xFF4A6CF7, 1.6f * d);
                kit.textCentered(c, levelLabels[i], cellRect.centerX(), cellRect.centerY() + 3 * d, cellRect.width() * 0.4f, Color.WHITE, true);
            } else {
                kit.fillPaint.setShader(null);
                kit.fillPaint.setColor(0xFF141A2E);
                c.drawRoundRect(cellRect, radius, radius, kit.fillPaint);
                kit.lockIcon(c, cellRect.centerX(), cellRect.centerY() - 4 * d, cellRect.width() * 0.4f, 0xFF5A6488);
            }
            float starSize = cellRect.width() * 0.24f;
            for (int s = 0; s < 3; s++) {
                float sx = cellRect.centerX() + (s - 1) * starSize * 1.05f;
                kit.star(c, sx, cellRect.bottom - starSize * 0.75f, starSize, s < stars, 255);
            }
        }
        c.restoreToCount(saveCount);
    }

    private void drawSettings(Canvas c) {
        float d = layout.dp;
        kit.textCentered(c, "Settings", layout.screenW / 2f, 42 * d, 26 * d, Color.WHITE, true);
        RectF back = buttons.containsKey(GameView.BTN_LEVELS_BACK) ? buttons.get(GameView.BTN_LEVELS_BACK) : null;
        if (back != null) {
            kit.panel(c, back, back.height() / 2f, pressedId == GameView.BTN_LEVELS_BACK ? 0xFF242C4C : 0xFF1B2240);
            c.save();
            c.rotate(180f, back.centerX(), back.centerY());
            kit.playIcon(c, back.centerX(), back.centerY(), back.height() * 0.5f, Color.WHITE);
            c.restore();
        }
        for (Map.Entry<Integer, RectF> e : buttons.entrySet()) {
            int id = e.getKey();
            RectF rect = e.getValue();
            if (id == GameView.BTN_SET_SOUND) kit.toggle(c, rect, "Sound", prefs.getSoundOn(), pressedId == id);
            else if (id == GameView.BTN_SET_VIBRATE) kit.toggle(c, rect, "Vibration", prefs.getVibrateOn(), pressedId == id);
            else if (id == GameView.BTN_SET_RESET) kit.button(c, rect, "Reset Progress", DrawKit.STYLE_DANGER, pressedId == id, true, id);
        }
        Paint small = kit.smallText();
        small.setColor(0xFF6B7494);
        kit.textCentered(c, "Block Brain v1.0", layout.screenW / 2f, layout.screenH - 26 * d, 12 * d, 0xFF6B7494, false);
    }

    private void drawGame(Canvas c) {
        drawHud(c);
        drawBoard(c);
        drawPowerBar(c);
        drawTray(c);
        drawDragPiece(c);
        particles.draw(c, kit.particlePaint);
        floats.draw(c, kit.floatTextPaint);
        if (comboMsg.length() > 0) {
            float t = Math.min(1f, comboMsgT);
            float pop = 1f + 0.25f * (float) Math.sin((1f - t) * 6f);
            kit.textPaint.setTextSize(26f * layout.dp * pop);
            kit.textPaint.setTypeface(kit.hugeText().getTypeface());
            kit.textPaint.setColor(0xFFFFC53D);
            kit.textPaint.setAlpha((int) (255 * t));
            kit.textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText(comboMsg, layout.board.centerX(), layout.board.top - 14f * layout.dp, kit.textPaint);
            kit.textPaint.setTextAlign(Paint.Align.LEFT);
        }
        if (bombMode) {
            kit.textCentered(c, "Tap a tile to blast — tap outside to cancel", layout.screenW / 2f, layout.hudTop.bottom + 16 * layout.dp, 13 * layout.dp, 0xFFFF8A1C, false);
        }
    }

    private void drawHud(Canvas c) {
        float d = layout.dp;
        RectF hud = layout.hudTop;
        float hs = hud.height();
        Paint small = kit.smallText();
        small.setColor(0xFF8A93B8);
        c.drawText(sLevel, hud.left, hud.top + hs * 0.30f, small);
        String goalText = session.levelDef != null ? session.levelDef.goalText() : "Chase your best score!";
        c.drawText(goalText, hud.left, hud.top + hs * 0.62f, small);
        if (session.mode == GameSession.MODE_PUZZLE) {
            Paint med = kit.medText();
            med.setColor(0xFFFFC53D);
            c.drawText(sGoal, hud.left, hud.top + hs * 0.96f, med);
        }
        float pulse = scorePulse * 4f * d;
        Paint textPaint = kit.textPaint;
        textPaint.setTextSize(Math.min(30 * d, hs * 0.52f) + pulse);
        textPaint.setTypeface(kit.hugeText().getTypeface());
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText(sScore, hud.centerX(), hud.top + hs * 0.50f, textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
        small.setColor(0xFF8A93B8);
        if (sMoves.length() > 0) kit.textCentered(c, sMoves, hud.centerX(), hud.top + hs * 0.82f, 12 * d, 0xFF8A93B8, false);
        else kit.textCentered(c, "Best: " + sBest, hud.centerX(), hud.top + hs * 0.82f, 12 * d, 0xFF8A93B8, false);
        RectF pb = layout.pauseBtn;
        kit.panel(c, pb, pb.height() / 2f, pressedId == GameView.BTN_GAME_PAUSE ? 0xFF242C4C : 0xFF1B2240);
        kit.pauseIcon(c, pb.centerX(), pb.centerY(), pb.height() * 0.4f, 0xFFDDE4FF);
    }

    private void drawBoard(Canvas c) {
        RectF b = layout.board;
        float cell = layout.cell;
        float inner = layout.cellInner;
        float inset = (cell - inner) / 2f;
        float d = layout.dp;
        kit.panel(c, b, 12 * d, 0xFF131A2E);
        kit.panelStroke(c, b, 12 * d, 0xFF2A355E, 1.5f * d);
        float shakeX = shake > 0f ? (float) Math.sin(animTime * 68f) * shake * 0.6f : 0f;
        float shakeY = shake > 0f ? (float) Math.abs(Math.sin(animTime * 53f)) * shake * 0.4f : 0f;
        c.save();
        c.translate(shakeX, shakeY);
        float reveal = Math.min(1f, revealT);
        float targetPulse = 0.5f + 0.5f * (float) Math.sin(animTime * 3.5f);
        for (int r = 0; r < 8; r++) {
            for (int col = 0; col < 8; col++) {
                int v = session.board.get(r, col);
                float x = b.left + col * cell + inset;
                float y = b.top + r * cell + inset;
                float s = inner;
                if (reveal < 1f) {
                    float delay = (r + col) * 0.022f;
                    float t = (reveal - delay) / 0.5f;
                    t = Math.max(0f, Math.min(1f, t));
                    if (t <= 0f) continue;
                    float sc = 0.6f + 0.4f * (1f - (1f - t) * (1f - t));
                    float cxp = x + s / 2f;
                    float cyp = y + s / 2f;
                    x = cxp - s * sc / 2f;
                    y = cyp - s * sc / 2f;
                    s = s * sc;
                }
                if (v == Cell.EMPTY) { kit.emptyCell(c, x, y, s); continue; }
                int type = Cell.type(v);
                if (type == Cell.TYPE_STONE) kit.stoneCell(c, x, y, s, r * 8 + col);
                else if (type == Cell.TYPE_ICE) kit.iceCell(c, x, y, s, Cell.color(v));
                else if (type == Cell.TYPE_TARGET) kit.targetCell(c, x, y, s, targetPulse);
                else kit.cell(c, x, y, s, Cell.color(v), 255);
            }
        }
        if (dragSlot >= 0 && ghostValid && ghostLines > 0) {
            kit.fillPaint.setShader(null);
            kit.fillPaint.setColor(Color.WHITE);
            float t = 0.5f + 0.5f * (float) Math.sin(animTime * 9f);
            kit.fillPaint.setAlpha((int) (40 + 50 * t));
            for (int r = 0; r < 8; r++) if (wouldRows[r]) c.drawRect(b.left, b.top + r * cell, b.right, b.top + (r + 1) * cell, kit.fillPaint);
            for (int col = 0; col < 8; col++) if (wouldCols[col]) c.drawRect(b.left + col * cell, b.top, b.left + (col + 1) * cell, b.bottom, kit.fillPaint);
            kit.fillPaint.setAlpha(255);
        }
        if (dragSlot >= 0 && ghostRow >= 0 && ghostRow < 8 && ghostCol >= 0 && ghostCol < 8) {
            Piece piece = session.getPieceAt(dragSlot);
            if (piece != null) {
                int color = ghostValid ? DrawKit.VALID_GHOST : DrawKit.INVALID_GHOST;
                kit.fillPaint.setShader(null);
                kit.fillPaint.setColor(color);
                kit.fillPaint.setAlpha(70);
                int[] cs = piece.shape.cells;
                int i = 0;
                while (i < cs.length) {
                    int rr = ghostRow + cs[i];
                    int cc = ghostCol + cs[i + 1];
                    if (rr >= 0 && rr < 8 && cc >= 0 && cc < 8) {
                        float x = b.left + cc * cell + inset;
                        float y = b.top + rr * cell + inset;
                        c.drawRoundRect(x, y, x + inner, y + inner, inner * 0.24f, inner * 0.24f, kit.fillPaint);
                    }
                    i += 2;
                }
                kit.fillPaint.setAlpha(255);
                kit.strokePaint.setColor(color);
                kit.strokePaint.setStrokeWidth(2f * d);
                i = 0;
                while (i < cs.length) {
                    int rr = ghostRow + cs[i];
                    int cc = ghostCol + cs[i + 1];
                    if (rr >= 0 && rr < 8 && cc >= 0 && cc < 8) {
                        float x = b.left + cc * cell + inset;
                        float y = b.top + rr * cell + inset;
                        c.drawRoundRect(x, y, x + inner, y + inner, inner * 0.24f, inner * 0.24f, kit.strokePaint);
                    }
                    i += 2;
                }
            }
        }
        if (hint != null) {
            Piece piece = session.getPieceAt(hint.slot);
            if (piece != null) {
                kit.strokePaint.setColor(0xFF35D98E);
                kit.strokePaint.setStrokeWidth((2.5f + 1.5f * (float) Math.sin(animTime * 6f)) * d);
                int[] cs = piece.shape.cells;
                int i = 0;
                while (i < cs.length) {
                    int rr = hint.row + cs[i];
                    int cc = hint.col + cs[i + 1];
                    if (rr >= 0 && rr < 8 && cc >= 0 && cc < 8) {
                        float x = b.left + cc * cell + inset;
                        float y = b.top + rr * cell + inset;
                        c.drawRoundRect(x, y, x + inner, y + inner, inner * 0.24f, inner * 0.24f, kit.strokePaint);
                    }
                    i += 2;
                }
            }
        }
        for (ClearFxPool.Fx fx : clearFx.pool) {
            if (!fx.active) continue;
            float t = animTime - fx.start;
            if (t < ClearFxPool.FLASH) {
                float a = 1f - t / ClearFxPool.FLASH;
                kit.fillPaint.setShader(null);
                kit.fillPaint.setColor(Color.WHITE);
                kit.fillPaint.setAlpha((int) (a * 170));
                for (int r = 0; r < 8; r++) if (fx.rows[r]) c.drawRect(b.left, b.top + r * cell, b.right, b.top + (r + 1) * cell, kit.fillPaint);
                for (int col = 0; col < 8; col++) if (fx.cols[col]) c.drawRect(b.left + col * cell, b.top, b.left + (col + 1) * cell, b.bottom, kit.fillPaint);
                kit.fillPaint.setAlpha(255);
            } else {
                float t2 = (t - ClearFxPool.FLASH) / ClearFxPool.SCALE;
                t2 = Math.max(0f, Math.min(1f, t2));
                float scale = 1f - 0.85f * t2;
                int alpha = (int) (255 * (1f - t2));
                for (int i = 0; i < fx.count; i++) {
                    if (!fx.vanish[i]) continue;
                    float cxp = b.left + (fx.c[i] + 0.5f) * cell;
                    float cyp = b.top + (fx.r[i] + 0.5f) * cell;
                    float s = inner * scale;
                    int color = fx.color[i] < 0 ? 0xFF8A93A8 : DrawKit.PALETTE[fx.color[i]];
                    kit.fillPaint.setShader(null);
                    kit.fillPaint.setColor(color);
                    kit.fillPaint.setAlpha(alpha);
                    c.drawRoundRect(cxp - s / 2f, cyp - s / 2f, cxp + s / 2f, cyp + s / 2f, s * 0.24f, s * 0.24f, kit.fillPaint);
                }
                kit.fillPaint.setAlpha(255);
            }
        }
        for (PlacementFxPool.Fx fx : placeFx.pool) {
            if (!fx.active) continue;
            float t = (animTime - fx.start) / PlacementFxPool.DURATION;
            float tf = Math.max(0f, Math.min(1f, t));
            float sc = PlacementFxPool.easeOutBack(tf);
            for (int i = 0; i < fx.count; i++) {
                float x = b.left + fx.c[i] * cell + inset;
                float y = b.top + fx.r[i] * cell + inset;
                float cellCx = x + inner / 2f;
                float cellCy = y + inner / 2f;
                float s = inner * sc;
                kit.fillPaint.setShader(null);
                kit.fillPaint.setColor(DrawKit.PALETTE[fx.color[i]]);
                kit.fillPaint.setAlpha(255);
                c.drawRoundRect(cellCx - s / 2f, cellCy - s / 2f, cellCx + s / 2f, cellCy + s / 2f, s * 0.24f, s * 0.24f, kit.fillPaint);
            }
        }
        c.restore();
    }

    private void drawPowerBar(Canvas c) {
        float d = layout.dp;
        for (int t = 0; t < PowerUps.COUNT; t++) {
            layout.powerRect(t, tmpRect);
            int id = GameView.BTN_POWER_BASE + t;
            int count = prefs.getPowerUp(t);
            boolean enabled = count > 0 && session.getState() == GameSession.STATE_PLAYING;
            boolean active = t == PowerUps.BOMB && bombMode;
            kit.fillPaint.setShader(null);
            kit.fillPaint.setColor(active ? 0xFFFF8A1C : (pressedId == id ? 0xFF242C4C : 0xFF1B2240));
            kit.fillPaint.setAlpha(enabled || active ? 255 : 90);
            c.drawCircle(tmpRect.centerX(), tmpRect.centerY(), tmpRect.width() / 2f, kit.fillPaint);
            kit.fillPaint.setAlpha(255);
            kit.panelStroke(c, tmpRect, tmpRect.width() / 2f, active ? 0xFFFF8A1C : 0xFF2A355E, 1.5f * d);
            kit.powerIcon(c, t, tmpRect.centerX(), tmpRect.centerY(), tmpRect.width() * 0.42f, enabled ? 0xFFDDE4FF : 0xFF5A6488);
            if (count > 0) {
                float badgeR = 9 * d;
                float bx = tmpRect.right - badgeR * 0.5f;
                float by = tmpRect.bottom - badgeR * 0.5f;
                kit.fillPaint.setShader(null);
                kit.fillPaint.setColor(0xFFFFC53D);
                c.drawCircle(bx, by, badgeR, kit.fillPaint);
                kit.textPaint.setTextSize(11 * d);
                kit.textPaint.setColor(0xFF3A2A00);
                kit.textPaint.setTextAlign(Paint.Align.CENTER);
                c.drawText(count + "", bx, by + 4 * d, kit.textPaint);
                kit.textPaint.setTextAlign(Paint.Align.LEFT);
            }
        }
    }

    private void drawTray(Canvas c) {
        float d = layout.dp;
        kit.panel(c, layout.tray, 14 * d, 0xFF111730);
        kit.panelStroke(c, layout.tray, 14 * d, 0xFF232C4E, 1f * d);
        for (int i = 0; i < 3; i++) {
            Piece piece = session.getPieceAt(i);
            if (piece == null) continue;
            if (i == dragSlot) continue;
            RectF slot = layout.slots[i];
            float t = (animTime - trayPopTime) / 0.25f;
            float tf = Math.max(0f, Math.min(1f, t));
            float pop = 0.7f + 0.3f * (1f - (1f - tf) * (1f - tf));
            ShapeDef shape = piece.shape;
            float cs = Math.min(slot.width() * 0.72f / shape.cols, slot.height() * 0.72f / shape.rows);
            float px = slot.centerX() - shape.cols * cs / 2f;
            float py = slot.centerY() - shape.rows * cs / 2f;
            c.save();
            c.scale(pop, pop, slot.centerX(), slot.centerY());
            drawPieceCells(c, piece, px, py, cs, 255);
            c.restore();
        }
    }

    private void drawPieceCells(Canvas c, Piece piece, float x, float y, float cellSize, int alpha) {
        int[] cs = piece.shape.cells;
        int i = 0;
        while (i < cs.length) {
            kit.cell(c, x + cs[i + 1] * cellSize, y + cs[i] * cellSize, cellSize, piece.colorIndex, alpha);
            i += 2;
        }
    }

    private void drawDragPiece(Canvas c) {
        Piece piece = session.getPieceAt(dragSlot);
        if (piece == null) return;
        ShapeDef shape = piece.shape;
        float cell = layout.cell;
        kit.fillPaint.setShader(null);
        kit.fillPaint.setColor(Color.BLACK);
        kit.fillPaint.setAlpha(60);
        int[] cs = shape.cells;
        int i = 0;
        while (i < cs.length) {
            float x = dragTopX + cs[i + 1] * cell;
            float y = dragTopY + cs[i] * cell + 5f * layout.dp;
            c.drawRoundRect(x, y, x + cell, y + cell, cell * 0.24f, cell * 0.24f, kit.fillPaint);
            i += 2;
        }
        kit.fillPaint.setAlpha(255);
        drawPieceCells(c, piece, dragTopX, dragTopY, cell, 255);
    }

    private void drawDialog(Canvas c) {
        if (dialog == Dialog.NONE || dialogAnim <= 0f) return;
        float d = layout.dp;
        kit.fillPaint.setShader(null);
        kit.fillPaint.setColor(Color.BLACK);
        kit.fillPaint.setAlpha((int) (dialogAnim * 150));
        c.drawRect(0f, 0f, layout.screenW, layout.screenH, kit.fillPaint);
        kit.fillPaint.setAlpha(255);
        RectF panel = layout.dialogPanel;
        float t = dialogAnim;
        float scale = 0.85f + 0.15f * (1f - (1f - t) * (1f - t));
        c.save();
        c.scale(scale, scale, panel.centerX(), panel.centerY());
        kit.panel(c, panel, 18 * d, 0xFF1A2140);
        kit.panelStroke(c, panel, 18 * d, 0xFF3A467E, 1.5f * d,
            (int) Math.min(255, Math.max(0, dialogAnim * 255)));
        float cx = panel.centerX();
        if (dialog == Dialog.PAUSE) {
            kit.textCentered(c, "Paused", cx, panel.top + 52 * d, 26 * d, Color.WHITE, true);
            kit.textCentered(c, session.scoring.getScore() + " points", cx, panel.top + 86 * d, 15 * d, 0xFF8A93B8, false);
            if (session.mode == GameSession.MODE_PUZZLE) {
                kit.textCentered(c, session.levelDef != null ? session.levelDef.goalText() : "", cx, panel.top + 112 * d, 14 * d, 0xFF8A93B8, false);
            }
            dialogButtons(c, "Resume", "Restart", "Main Menu");
        } else if (dialog == Dialog.GAME_OVER) {
            kit.textCentered(c, "Game Over", cx, panel.top + 54 * d, 28 * d, 0xFFFF4D6D, true);
            kit.textCentered(c, session.scoring.getScore() + "", cx, panel.top + 104 * d, 40 * d, Color.WHITE, true);
            if (session.scoring.getNewBestThisRun()) kit.textCentered(c, "New Best!", cx, panel.top + 132 * d, 15 * d, 0xFFFFC53D, false);
            else kit.textCentered(c, "Best: " + session.scoring.getBest(), cx, panel.top + 132 * d, 15 * d, 0xFF8A93B8, false);
            dialogButtons(c, "Play Again", "Main Menu", null);
        } else if (dialog == Dialog.LEVEL_WIN) {
            kit.textCentered(c, "Level " + (session.levelIndex + 1) + " Complete!", cx, panel.top + 46 * d, 24 * d, 0xFF35D98E, true);
            int stars = session.earnedStars();
            float starSize = 38 * d;
            for (int i = 0; i < 3; i++) {
                float sx = cx + (i - 1) * starSize * 1.35f;
                float sy = panel.top + 124 * d;
                float sc = 1f;
                if (i < winStarsShown) {
                    float st = ((winStarT - (0.4f + i * 0.45f)) / 0.25f);
                    st = Math.max(0f, Math.min(1f, st));
                    sc = 0.4f + 0.6f * (1f + 0.5f * (1f - st) * (float) Math.sin(st * 6.28f));
                }
                c.save();
                c.scale(sc, sc, sx, sy);
                kit.star(c, sx, sy, starSize, i < winStarsShown && i < stars, 255);
                c.restore();
            }
            float winT = Math.min(1f, winScoreT);
            float winE = 1f - (1f - winT) * (1f - winT);
            int winDisp = (int) (session.scoring.getScore() * winE);
            kit.textCentered(c, winDisp + "", cx, panel.top + 82 * d, 28 * d, Color.WHITE, true);
            String reward = "Moves: " + session.movesUsed + "    Reward: +" + (20 * stars) + " coins";
            if (milestoneClaimedThisWin) reward += "   + milestone bonus!";
            kit.textCentered(c, reward, cx, panel.top + 166 * d, 12 * d, 0xFF8A93B8, false);
            if (session.levelIndex + 1 < LevelManager.COUNT) dialogButtons(c, "Next Level", "Replay", "Main Menu");
            else dialogButtons(c, "All Complete!", "Replay", "Main Menu");
        } else if (dialog == Dialog.LEVEL_FAIL) {
            kit.textCentered(c, "Level Failed", cx, panel.top + 52 * d, 26 * d, 0xFFFF4D6D, true);
            String reason = session.getFailReason();
            if (reason == null || reason.length() == 0) {
                reason = session.movesLeft == 0 ? GameSession.REASON_NO_MOVES : GameSession.REASON_NO_SPACE;
            }
            kit.textCentered(c, reason, cx, panel.top + 92 * d, 15 * d, 0xFF8A93B8, false);
            dialogButtons(c, "Retry", "Main Menu", null);
        } else if (dialog == Dialog.CONFIRM_RESET) {
            kit.textCentered(c, "Reset Progress?", cx, panel.top + 52 * d, 24 * d, Color.WHITE, true);
            kit.textCentered(c, "All levels, stars, coins and", cx, panel.top + 88 * d, 14 * d, 0xFF8A93B8, false);
            kit.textCentered(c, "power-ups will be erased.", cx, panel.top + 108 * d, 14 * d, 0xFF8A93B8, false);
            dialogButtons(c, "Reset", "Cancel", null);
        } else if (dialog == Dialog.INTRO) {
            int introLevel = pendingIntroLevel >= 0 ? pendingIntroLevel : session.levelIndex;
            kit.textCentered(c, "Level " + (introLevel + 1), cx, panel.top + 44 * d, 28 * d, Color.WHITE, true);
            kit.textCentered(c, introDef != null ? introDef.goalText() : "", cx, panel.top + 84 * d, 15 * d, 0xFF8A93B8, false);
            int tier = introLevel / 50;
            tier = Math.max(0, Math.min(LevelManager.PAGES - 1, tier));
            String badge = LevelManager.badgeForTier(tier);
            kit.textCentered(c, badge.isEmpty() ? "Warm-up" : "Difficulty: " + badge, cx, panel.top + 118 * d, 14 * d, 0xFFFFC53D, false);
            dialogButtons(c, "Start", "Cancel", null);
        }
        c.restore();
    }

    private void dialogButtons(Canvas canvas, String a, String b, String c) {
        for (Map.Entry<Integer, RectF> e : buttons.entrySet()) {
            int id = e.getKey();
            if (id < GameView.BTN_DLG_A || id > GameView.BTN_DLG_C) continue;
            String label = id == GameView.BTN_DLG_A ? a : (id == GameView.BTN_DLG_B ? b : c);
            if (label == null) continue;
            int style = id == GameView.BTN_DLG_A ? DrawKit.STYLE_PRIMARY : DrawKit.STYLE_SECOND;
            kit.button(canvas, e.getValue(), label, style, pressedId == id, true, id);
        }
    }

    private void drawToast(Canvas c) {
        if (toastT <= 0f || toastText == null || toastText.length() == 0) return;
        float d = layout.dp;
        int alpha = (int) (Math.min(1f, toastT) * 235);
        kit.fillPaint.setShader(null);
        kit.fillPaint.setColor(0xFF242C4C);
        kit.fillPaint.setAlpha(alpha);
        c.drawRoundRect(layout.toast, layout.toast.height() / 2f, layout.toast.height() / 2f, kit.fillPaint);
        kit.fillPaint.setAlpha(255);
        kit.textCentered(c, toastText, layout.toast.centerX(), layout.toast.centerY() + 5 * d, 13 * d, (alpha << 24) | 0x00FFFFFF, false);
    }

    private void drawTutorial(Canvas c) {
        float d = layout.dp;
        float cx = layout.screenW / 2f;
        float panelTop = (layout.screenH - 300 * d) / 2f;
        float panelBottom = panelTop + 300 * d;
        RectF panelRect = tutorialPanelRect;
        panelRect.set(cx - 150 * d, panelTop, cx + 150 * d, panelBottom);
        kit.fillPaint.setShader(null);
        kit.fillPaint.setColor(Color.BLACK);
        kit.fillPaint.setAlpha(160);
        c.drawRect(0f, 0f, layout.screenW, layout.screenH, kit.fillPaint);
        kit.fillPaint.setAlpha(255);
        float t = PlacementFxPool.easeOutBack(Math.max(0f, Math.min(1f, animTime / 0.45f)));
        float scale = 0.85f + 0.15f * (1f - (1f - t) * (1f - t));
        c.save();
        c.scale(scale, scale, cx, (panelTop + panelBottom) / 2f);
        kit.panel(c, panelRect, 18 * d, 0xFF1A2140);
        kit.panelStroke(c, panelRect, 18 * d, 0xFF3A467E, 1.5f * d);
        String[] titles = { "Step 1", "Step 2", "Step 3" };
        String[] bodies = { "Drag the piece from the tray", "Drop it on the glowing grid", "Clear lines to score!" };
        kit.textCentered(c, titles[tutorialStep], cx, panelTop + 70 * d, 30 * d, Color.WHITE, true);
        kit.textCentered(c, bodies[tutorialStep], cx, panelTop + 112 * d, 15 * d, 0xFF8A93B8, false);
        float dotY = panelTop + 182 * d + 30f * d * (0.5f + 0.5f * (float) Math.sin(animTime * 5f));
        kit.fillPaint.setShader(null);
        kit.fillPaint.setColor(0xFFFFC53D);
        kit.fillPaint.setAlpha(255);
        c.drawCircle(cx, dotY, 10 * d, kit.fillPaint);
        kit.fillPaint.setAlpha(255);
        c.restore();
        RectF skip = buttons.containsKey(GameView.BTN_TUT_SKIP) ? buttons.get(GameView.BTN_TUT_SKIP) : emptyRect;
        kit.button(c, skip, "Skip", DrawKit.STYLE_SECOND, pressedId == GameView.BTN_TUT_SKIP, true, GameView.BTN_TUT_SKIP);
        RectF next = buttons.containsKey(GameView.BTN_TUT_NEXT) ? buttons.get(GameView.BTN_TUT_NEXT) : emptyRect;
        kit.button(c, next, tutorialStep >= 2 ? "Got it!" : "Next", DrawKit.STYLE_PRIMARY, pressedId == GameView.BTN_TUT_NEXT, true, GameView.BTN_TUT_NEXT);
    }
}
