package com.mobodevs.blockbrain;

import java.util.Random;

public class GameSession {

    public static final int MODE_ENDLESS = 0;
    public static final int MODE_PUZZLE = 1;

    public static final int STATE_PLAYING = 0;
    public static final int STATE_WON = 1;
    public static final int STATE_GAME_OVER = 2;
    public static final int STATE_LEVEL_FAILED = 3;

    public static final String REASON_NO_MOVES = "Out of moves";
    public static final String REASON_NO_SPACE = "No space for pieces";

    private final Prefs prefs;
    private GameCallbacks callbacks;

    public GameSession(Prefs prefs, GameCallbacks callbacks) {
        this.prefs = prefs;
        this.callbacks = callbacks;
        this.scoring = new ScoreManager(prefs);
    }

    public GameCallbacks getCallbacks() {
        return callbacks;
    }

    public void setCallbacks(GameCallbacks v) {
        callbacks = v;
    }

    public static class Hint {
        public final int slot;
        public final int row;
        public final int col;

        public Hint(int slot, int row, int col) {
            this.slot = slot;
            this.row = row;
            this.col = col;
        }
    }

    public static class MoveResult {
        public int cellsPlaced;
        public int lines;
        public int clearedCount;
        public int stonesBroken;
        public int iceBreaks;
        public int lockedBreaks;
        public int targetLines;
        public int scoreGained;
        public int combo;
        public boolean refilled;
        public int powerUpAwarded = -1;
        public boolean goalReached;
        public boolean stateChanged;
    }

    public static class PendingOutcome {
        public final int state;
        public final String failReason;

        public PendingOutcome(int state) {
            this(state, "");
        }

        public PendingOutcome(int state, String failReason) {
            this.state = state;
            this.failReason = failReason;
        }
    }

    public final Board board = new Board();

    public Piece[] tray = new Piece[3];

    public int mode = MODE_ENDLESS;

    private int state = STATE_PLAYING;

    private String failReason = "";

    private PendingOutcome pendingOutcome;

    public PendingOutcome getPendingOutcomeNow() {
        return pendingOutcome;
    }

    public PendingOutcome consumePendingOutcome() {
        PendingOutcome o = pendingOutcome;
        pendingOutcome = null;
        if (o != null) {
            state = o.state;
            failReason = o.failReason;
        }
        return o;
    }

    public int getState() {
        return state;
    }

    public String getFailReason() {
        return failReason;
    }

    public int levelIndex = -1;
    public LevelDef levelDef;

    private int queuePos = 0;

    private boolean milestonePending;

    public int movesUsed = 0;
    public int movesLeft = -1;

    public int combo = 0;

    public int linesCleared = 0;
    public int stonesBroken = 0;
    public int targetLinesCleared = 0;

    public final ScoreManager scoring;

    private final PieceGenerator generator = new PieceGenerator();
    private final Random rng = new Random(System.nanoTime());

    private static class Snapshot {
        public final int[] cells;
        public final int[] trayIds;
        public final int[] trayColors;
        public final int score;
        public final int combo;
        public final int movesUsed;
        public final int movesLeft;
        public final int lines;
        public final int stones;
        public final int targets;
        public final int queuePos;
        public final boolean comboRewardGiven;
        public final boolean milestonePending;
        public final String failReason;

        public Snapshot(int[] cells, int[] trayIds, int[] trayColors, int score, int combo,
                        int movesUsed, int movesLeft, int lines, int stones, int targets,
                        int queuePos, boolean comboRewardGiven, boolean milestonePending, String failReason) {
            this.cells = cells;
            this.trayIds = trayIds;
            this.trayColors = trayColors;
            this.score = score;
            this.combo = combo;
            this.movesUsed = movesUsed;
            this.movesLeft = movesLeft;
            this.lines = lines;
            this.stones = stones;
            this.targets = targets;
            this.queuePos = queuePos;
            this.comboRewardGiven = comboRewardGiven;
            this.milestonePending = milestonePending;
            this.failReason = failReason;
        }
    }

    private Snapshot undoSnapshot;

    private boolean comboRewardGiven = false;

    public void startPuzzle(int index) {
        mode = MODE_PUZZLE;
        levelIndex = index;
        levelDef = LevelManager.level(index);
        LevelDef def = levelDef;
        board.reset();
        System.arraycopy(def.cells, 0, board.cells, 0, 64);
        scoring.reset();
        combo = 0;
        movesUsed = 0;
        movesLeft = def.moveLimit > 0 ? def.moveLimit : -1;
        linesCleared = 0;
        stonesBroken = 0;
        targetLinesCleared = 0;
        undoSnapshot = null;
        comboRewardGiven = false;
        milestonePending = false;
        pendingOutcome = null;
        state = STATE_PLAYING;
        failReason = "";
        queuePos = 0;
        tray = nextPuzzleTray();
        callbacks.onGameStarted(MODE_PUZZLE, index);
    }

    public void startEndless(boolean resumeSaved) {
        mode = MODE_ENDLESS;
        levelIndex = -1;
        levelDef = null;
        state = STATE_PLAYING;
        undoSnapshot = null;
        comboRewardGiven = false;
        milestonePending = false;
        pendingOutcome = null;
        failReason = "";
        if (resumeSaved && loadEndless()) {
            callbacks.onGameStarted(MODE_ENDLESS, -1);
            return;
        }
        board.reset();
        scoring.reset();
        combo = 0;
        movesUsed = 0;
        movesLeft = -1;
        linesCleared = 0;
        stonesBroken = 0;
        targetLinesCleared = 0;
        state = STATE_PLAYING;
        tray = generator.generateTray(board, rng, endlessDifficulty());
        saveEndless();
        callbacks.onGameStarted(MODE_ENDLESS, -1);
    }

    public void restart() {
        if (mode == MODE_PUZZLE) startPuzzle(levelIndex);
        else startEndless(false);
    }

    public float endlessDifficulty() {
        return Math.max(0f, Math.min(1f, scoring.getScore() / 4000f));
    }

    private Piece[] nextPuzzleTray() {
        int[] q = levelDef != null ? levelDef.queue : null;
        if (q == null || q.length == 0) return generator.generateTray(board, rng, currentDifficulty());
        Piece[] tray = new Piece[3];
        int i = 0;
        while (i < 3 && queuePos + i < q.length) {
            int packed = q[queuePos + i];
            tray[i] = new Piece(packed >> 8, packed & 0xFF);
            i++;
        }
        queuePos += 3;
        while (i < 3) { tray[i] = generator.randomPiece(rng, currentDifficulty()); i++; }
        return tray;
    }

    public Piece getPieceAt(int slot) {
        if (slot < 0 || slot >= tray.length) return null;
        return tray[slot];
    }

    public boolean anyMoveAvailable() {
        for (Piece p : tray) {
            if (p == null) continue;
            for (int r = 0; r <= 8 - p.shape.rows; r++) {
                for (int c = 0; c <= 8 - p.shape.cols; c++) {
                    if (board.canPlace(p, r, c)) return true;
                }
            }
        }
        return false;
    }

    public MoveResult place(int slot, int row, int col) {
        if (state != STATE_PLAYING) return null;
        Piece piece = tray[slot];
        if (piece == null) return null;
        if (!board.canPlace(piece, row, col)) return null;

        saveUndoSnapshot();

        board.place(piece, row, col);
        tray[slot] = null;
        movesUsed++;
        if (movesLeft > 0) movesLeft--;
        int gainedPlace = scoring.onPlace(piece.shape.size);

        MoveResult result = new MoveResult();
        result.cellsPlaced = piece.shape.size;

        if (board.findFullLines() > 0) {
            combo++;
            board.applyClears(combo);
            Board.ClearResult clr = board.lastClear;
            int pts = scoring.onClear(clr.clearedCount, clr.lines, combo);
            result.lines = clr.lines;
            result.clearedCount = clr.clearedCount;
            result.stonesBroken = clr.stoneCount;
            result.iceBreaks = clr.iceCount;
            result.lockedBreaks = clr.lockedCount;
            result.targetLines = clr.targetLines;
            result.combo = combo;
            result.scoreGained = gainedPlace + pts;
            linesCleared += clr.lines;
            stonesBroken += clr.stoneCount;
            targetLinesCleared += clr.targetLines;

            if (combo >= 3 && !comboRewardGiven) {
                comboRewardGiven = true;
                int type = rng.nextInt(PowerUps.COUNT);
                prefs.addPowerUp(type, 1);
                result.powerUpAwarded = type;
            }
        } else {
            combo = 0;
            comboRewardGiven = false;
            result.scoreGained = gainedPlace;
        }

        if (tray[0] == null && tray[1] == null && tray[2] == null) {
            tray = (mode == MODE_PUZZLE) ? nextPuzzleTray() : generator.generateTray(board, rng, currentDifficulty());
            result.refilled = true;
        }

        pendingOutcome = null;
        if (mode == MODE_PUZZLE && goalReached()) {
            pendingOutcome = new PendingOutcome(STATE_WON);
            result.goalReached = true;
            LevelDef def = levelDef;
            int progress = goalProgressValue();
            android.util.Log.i(
                "BlockBrain",
                "LEVEL COMPLETE: level=" + (levelIndex + 1) + " goalType=" + Goal.name(def.goalType) + " " +
                    "progress=" + progress + "/" + def.goalCount + " score=" + scoring.getScore() + " moves=" + movesUsed            );
            applyWinRewards();
        } else if (movesLeft == 0 && mode == MODE_PUZZLE && !goalReached()) {
            pendingOutcome = new PendingOutcome(STATE_LEVEL_FAILED, REASON_NO_MOVES);
            logFailure();
        } else if (!anyMoveAvailable()) {
            pendingOutcome = new PendingOutcome(
                mode == MODE_ENDLESS ? STATE_GAME_OVER : STATE_LEVEL_FAILED, REASON_NO_SPACE            );
            logFailure();
        }

        result.stateChanged = pendingOutcome != null;
        if (mode == MODE_ENDLESS && pendingOutcome == null) saveEndless();
        return result;
    }

    private float currentDifficulty() {
        if (mode == MODE_PUZZLE) {
            return Math.max(0, levelIndex) / 999f;
        } else {
            return endlessDifficulty();
        }
    }

    private void logFailure() {
        LevelDef def = levelDef;
        String level = levelIndex >= 0 ? (levelIndex + 1) + "" : "endless";
        String progress = def != null ? (goalProgressValue() + "/" + def.goalCount) : "-";
        android.util.Log.i(
            "BlockBrain",
            "LEVEL FAILED: level=" + level + " reason=\"" + failReason + "\" movesLeft=" + movesLeft + " " +
                "score=" + scoring.getScore() + " progress=" + progress        );
    }

    public boolean goalReached() {
        LevelDef def = levelDef;
        if (def == null) return false;
        if (!Goal.isReached(def.goalType, linesCleared, stonesBroken, scoring.getScore(), targetLinesCleared, def.goalCount)) return false;
        if (def.goalType2 >= 0 && !Goal.isReached(def.goalType2, linesCleared, stonesBroken, scoring.getScore(), targetLinesCleared, def.goalCount2)) return false;
        return true;
    }

    public String goalProgressText() {
        LevelDef def = levelDef;
        if (def == null) return "";
        StringBuilder text = new StringBuilder();
        text.append(Goal.progressValue(def.goalType, linesCleared, stonesBroken, scoring.getScore(), targetLinesCleared));
        if (def.goalType2 >= 0) text.append(" & ").append(Goal.progressValue(def.goalType2, linesCleared, stonesBroken, scoring.getScore(), targetLinesCleared));
        return text.toString();
    }

    public int goalProgressValue() {
        LevelDef def = levelDef;
        if (def == null) return 0;
        return Goal.progressValue(def.goalType, linesCleared, stonesBroken, scoring.getScore(), targetLinesCleared);
    }

    private void applyWinRewards() {
        if (levelDef == null) return;
        int stars = earnedStars();
        prefs.setCoins(prefs.getCoins() + 20 * stars);
        prefs.addPowerUp(rng.nextInt(PowerUps.COUNT), 1);
        prefs.setStars(levelIndex, stars);
        if (levelIndex + 1 > prefs.getUnlockedLevel() && levelIndex + 1 < LevelManager.COUNT) {
            prefs.setUnlockedLevel(levelIndex + 1);
        }
        if (levelIndex + 1 > prefs.getCurrentLevel() && levelIndex + 1 < LevelManager.COUNT) {
            prefs.setCurrentLevel(levelIndex + 1);
        }
        milestonePending = LevelManager.isMilestone(levelIndex) && !prefs.getMilestoneClaimed(levelIndex);
        callbacks.onLevelComplete(levelIndex, stars, movesUsed);
    }

    public int claimMilestone() {
        if (!milestonePending) return 0;
        milestonePending = false;
        int n = LevelManager.milestoneNumber(levelIndex);
        prefs.setCoins(prefs.getCoins() + LevelManager.milestoneCoins(n));
        int bundle = LevelManager.milestonePowerUps(n);
        for (int t = 0; t < PowerUps.COUNT; t++) prefs.addPowerUp(t, bundle);
        prefs.setMilestoneClaimed(levelIndex);
        if (n >= LevelManager.COUNT / 50) prefs.setMasterBadge(true);
        callbacks.onMilestoneReward(levelIndex + 1);
        return levelIndex + 1;
    }

    public int earnedStars() {
        LevelDef def = levelDef;
        if (def == null) return 1;
        int par = Math.max(1, def.parMoves);
        if (movesUsed <= par) return 3;
        if (movesUsed <= par * 2) return 2;
        return 1;
    }

    public boolean canUndo() {
        return undoSnapshot != null && state == STATE_PLAYING && pendingOutcome == null;
    }

    public boolean doUndo() {
        Snapshot snap = undoSnapshot;
        if (snap == null) return false;
        if (state != STATE_PLAYING || pendingOutcome != null) return false;
        board.restore(snap.cells);
        for (int i = 0; i < 3; i++) {
            tray[i] = snap.trayIds[i] >= 0 ? new Piece(snap.trayIds[i], snap.trayColors[i]) : null;
        }
        scoring.reset();
        scoring.restoreScore(snap.score);
        combo = snap.combo;
        movesUsed = snap.movesUsed;
        movesLeft = snap.movesLeft;
        linesCleared = snap.lines;
        stonesBroken = snap.stones;
        targetLinesCleared = snap.targets;
        queuePos = snap.queuePos;
        comboRewardGiven = snap.comboRewardGiven;
        milestonePending = snap.milestonePending;
        failReason = snap.failReason;
        undoSnapshot = null;
        prefs.addPowerUp(PowerUps.UNDO, -1);
        callbacks.onPowerUpUsed(PowerUps.UNDO);
        if (mode == MODE_ENDLESS) saveEndless();
        return true;
    }

    public boolean doShuffle() {
        if (state != STATE_PLAYING) return false;
        boolean ok = (mode == MODE_PUZZLE) ? rotateTray() : generator.rerollTray(tray, board, rng, currentDifficulty());
        if (!ok) return false;
        prefs.addPowerUp(PowerUps.SHUFFLE, -1);
        callbacks.onPowerUpUsed(PowerUps.SHUFFLE);
        if (mode == MODE_ENDLESS) saveEndless();
        return true;
    }

    /** Rotates the pieces already in the tray. The level queue is fixed and
     *  must never be advanced by a power-up, or the recorded solution breaks. */
    private boolean rotateTray() {
        int[] occupied = new int[3];
        int n = 0;
        for (int i = 0; i < 3; i++) if (tray[i] != null) occupied[n++] = i;
        if (n < 2) return false;
        Piece first = tray[occupied[0]];
        for (int i = 0; i < n - 1; i++) tray[occupied[i]] = tray[occupied[i + 1]];
        tray[occupied[n - 1]] = first;
        return true;
    }

    public Hint computeHint() {
        if (state != STATE_PLAYING) return null;
        boolean[] rows = new boolean[8];
        boolean[] cols = new boolean[8];
        Hint best = null;
        float bestH = -1f;
        for (int slot = 0; slot < 3; slot++) {
            Piece p = tray[slot];
            if (p == null) continue;
            for (int r = 0; r <= 8 - p.shape.rows; r++) for (int c = 0; c <= 8 - p.shape.cols; c++) {
                int lines = board.wouldClearLines(p, r, c, rows, cols);
                if (lines < 0) continue;
                int adjacency = 0;
                int[] cs = p.shape.cells;
                int i = 0;
                while (i < cs.length) {
                    int rr = r + cs[i];
                    int cc = c + cs[i + 1];
                    if (rr > 0 && board.cells[(rr - 1) * 8 + cc] != Cell.EMPTY) adjacency++;
                    if (rr < 7 && board.cells[(rr + 1) * 8 + cc] != Cell.EMPTY) adjacency++;
                    if (cc > 0 && board.cells[rr * 8 + cc - 1] != Cell.EMPTY) adjacency++;
                    if (cc < 7 && board.cells[rr * 8 + cc + 1] != Cell.EMPTY) adjacency++;
                    i += 2;
                }
                float centerPull = -((float) Math.abs(r + p.shape.rows / 2f - 3.5f) + (float) Math.abs(c + p.shape.cols / 2f - 3.5f));
                float h = lines * 100f + adjacency * 4f + centerPull * 0.6f;
                if (h > bestH) {
                    bestH = h;
                    best = new Hint(slot, r, c);
                }
            }
        }
        if (best != null) {
            prefs.addPowerUp(PowerUps.HINT, -1);
            callbacks.onPowerUpUsed(PowerUps.HINT);
        }
        return best;
    }

    public int doBomb(int row, int col) {
        if (state != STATE_PLAYING || pendingOutcome != null) return -1;
        if (row < 0 || row > 7 || col < 0 || col > 7) return -1;
        int potential = 0;
        for (int r = Math.max(0, row - 1); r <= Math.min(7, row + 1); r++) {
            for (int c = Math.max(0, col - 1); c <= Math.min(7, col + 1); c++) {
                if (board.cells[r * 8 + c] != Cell.EMPTY) potential++;
            }
        }
        if (potential == 0) return -1;

        saveUndoSnapshot();
        int destroyed = 0;
        int stones = 0;
        board.lastClear.reset();
        for (int r = Math.max(0, row - 1); r <= Math.min(7, row + 1); r++) {
            for (int c = Math.max(0, col - 1); c <= Math.min(7, col + 1); c++) {
                int i = r * 8 + c;
                int v = board.cells[i];
                if (v == Cell.EMPTY) continue;
                if (Cell.type(v) == Cell.TYPE_STONE) stones++;
                board.lastClear.addCleared(r, c, Cell.color(v));
                board.cells[i] = Cell.EMPTY;
                destroyed++;
            }
        }
        scoring.onBomb(destroyed);
        combo = 0;
        comboRewardGiven = false;
        stonesBroken += stones;
        prefs.addPowerUp(PowerUps.BOMB, -1);
        callbacks.onPowerUpUsed(PowerUps.BOMB);

        pendingOutcome = null;
        if (mode == MODE_PUZZLE && goalReached()) {
            pendingOutcome = new PendingOutcome(STATE_WON);
            applyWinRewards();
        } else if (!anyMoveAvailable()) {
            failReason = REASON_NO_SPACE;
            pendingOutcome = new PendingOutcome(
                mode == MODE_ENDLESS ? STATE_GAME_OVER : STATE_LEVEL_FAILED, REASON_NO_SPACE);
            logFailure();
        }
        if (mode == MODE_ENDLESS && pendingOutcome == null) saveEndless();
        return destroyed;
    }

    private void saveUndoSnapshot() {
        int[] ids = { -1, -1, -1 };
        int[] colors = new int[3];
        for (int i = 0; i < 3; i++) {
            Piece p = tray[i];
            if (p != null) { ids[i] = p.shapeId; colors[i] = p.colorIndex; }
        }
        undoSnapshot = new Snapshot(
            board.snapshot(), ids, colors,
            scoring.getScore(), combo, movesUsed, movesLeft,
            linesCleared, stonesBroken, targetLinesCleared,
            queuePos, comboRewardGiven, milestonePending, failReason);
    }

    public void saveEndless() {
        if (mode != MODE_ENDLESS || state != STATE_PLAYING) return;
        StringBuilder sb = new StringBuilder(200);
        sb.append("E1|").append(board.serialize());
        for (int i = 0; i < 3; i++) {
            Piece p = tray[i];
            sb.append('|');
            if (p != null) sb.append(p.shapeId).append('.').append(p.colorIndex); else sb.append('-');
        }
        sb.append('|').append(scoring.getScore());
        sb.append('|').append(combo);
        sb.append('|').append(movesUsed);
        prefs.setEndlessSave(sb.toString());
    }

    private boolean loadEndless() {
        String s = prefs.getEndlessSave();
        if (s == null) return false;
        try {
            String[] parts = s.split("\\|");
            if (parts.length < 8 || !parts[0].equals("E1")) return false;
            int[] savedCells = new int[64];
            int[] savedIds = { -1, -1, -1 };
            int[] savedColors = new int[3];
            if (!board.deserialize(parts[1])) return false;
            System.arraycopy(board.cells, 0, savedCells, 0, 64);

            for (int i = 0; i < 3; i++) {
                String seg = parts[2 + i];
                if (seg.equals("-")) continue;
                int dot = seg.indexOf('.');
                if (dot <= 0) return false;
                int id = Integer.parseInt(seg.substring(0, dot));
                int color = Integer.parseInt(seg.substring(dot + 1));
                if (id < 0 || id >= PieceShapes.ALL.size() ||
                    color < 0 || color >= Cell.TARGET_COLOR) return false;
                savedIds[i] = id;
                savedColors[i] = color;
            }
            int score = Integer.parseInt(parts[5]);
            int savedCombo = Integer.parseInt(parts[6]);
            int savedMoves = Integer.parseInt(parts[7]);
            if (score < 0 || savedCombo < 0 || savedMoves < 0) return false;

            System.arraycopy(savedCells, 0, board.cells, 0, 64);
            for (int i = 0; i < 3; i++) {
                tray[i] = savedIds[i] >= 0 ? new Piece(savedIds[i], savedColors[i]) : null;
            }
            if (!anyMoveAvailable()) return false;
            scoring.reset();
            scoring.restoreScore(score);
            combo = savedCombo;
            movesUsed = savedMoves;
            movesLeft = -1;
            linesCleared = 0;
            stonesBroken = 0;
            targetLinesCleared = 0;
            failReason = "";
            undoSnapshot = null;
            pendingOutcome = null;
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public void clearEndlessSave() { prefs.setEndlessSave(null); }

    public boolean hasEndlessSave() { return prefs.getEndlessSave() != null; }
}
