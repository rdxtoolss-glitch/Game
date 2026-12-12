package com.mobodevs.blockbrain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Procedural generator for the 1000-level Puzzle Mode.
 *
 * NOTHING is stored as data: every level is rebuilt on demand from a
 * deterministic seed (`level * 7919 + 13`, bumped per retry attempt), so
 * level N is identical on every device and every attempt, and only the level
 * being played (plus the queued next one) is ever generated.
 *
 * SOLVABILITY BY CONSTRUCTION ("reverse-play"):
 *  1. Warm-up phase — random pieces are dropped on an empty board (avoiding
 *     line clears) until the difficulty curve's pre-fill target is reached.
 *     That board becomes the level's start state.
 *  2. Special blocks (stone / ice / target / locked) are converted onto it.
 *  3. Solution phase — from that start state the simulation plays the REAL
 *     game mechanics (fixed 3-piece tray, refill on empty, combo clears) with
 *     a deterministic goal-aware policy until every objective is met. Every
 *     tray it drew and every placement it made is recorded.
 *  4. The level = start board + goal + the recorded piece queue. Because the
 *     recorded playthrough is a valid solution, the level is solvable by
 *     construction.
 *  5. Verification — the recorded solution is replayed through the exact
 *     mechanics, and an independent DFS solver (node-limited) must find a
 *     solution within the move limit. The solver shares the simulation's
 *     deterministic move ordering, so its greedy path is exactly the recorded
 *     solution and it confirms levels quickly; it still backtracks and
 *     explores alternatives when the greedy path stalls. If the DFS cannot
 *     confirm within its node budget the level is regenerated with a bumped
 *     seed; the replay-verified level remains a safe fallback (it IS
 *     solvable) and the debug verifier logs it.
 *
 * One generation is only a couple of bounded simulations — far below the
 * 300 ms budget (measured in [LevelDebug]).
 */
public final class LevelGenerator {

    public static final int MAX_LEVEL = 1000;
    public static final int LEVELS_PER_TIER = 50;

    /** Trace sink for offline verification; a local interface keeps API 21 compatible. */
    public interface TraceSink {
        void accept(String message);
    }

    private static TraceSink debugTrace = null;

    private LevelGenerator() {
    }

    /** Base seed for a 1-based level number. Same level => same level, always. */
    public static long seedFor(int level) {
        return level * 7919L + 13L;
    }

    public static void setDebugTrace(TraceSink sink) {
        debugTrace = sink;
    }

    private static void trace(String msg) {
        if (debugTrace != null) debugTrace.accept(msg);
    }

    // ------------------------------------------------------------------ params

    /** All difficulty-curve numbers for one level, in one place. */
    public static final class Params {

        public final int level;
        /** 0.0 at level 1 → 1.0 at level 1000. */
        public final float d;
        /** 0..19; each of the 20 tiers is harder than the last. */
        public final int tier;
        /** Difficulty breather every 10th level — EXCEPT milestones (50, 100,
         *  ... 1000): those must always be peak celebrations, and level 1000
         *  must be the hardest level in the game. */
        public final boolean breather;

        /** Special-block unlock levels. */
        public boolean isStonesAllowed() {
            return level >= 21;
        }

        public boolean isIceAllowed() {
            return level >= 61;
        }

        public boolean isTargetsAllowed() {
            return level >= 101;
        }

        public boolean isLockedAllowed() {
            return level >= 201;
        }

        public boolean isMixedAllowed() {
            return level >= 351;
        }

        /** Chance of a two-objective (mixed) level once unlocked. */
        public float getMixedChance() {
            return isMixedAllowed() ? 0.25f + 0.55f * d : 0f;
        }

        /** Target pre-filled cells: ~5% of the grid at level 1 → ~65% at 1000. */
        public int prefillCells;

        /** Spare moves over the minimum solution: +8 at level 1 → +0 at 1000. */
        public final int spareMoves;

        /** Cap on the solution search (harder levels may need more moves). */
        public final int solutionCap;

        public Params(int level) {
            this.level = level;
            this.d = (level - 1) / 999f;
            this.tier = (level - 1) / LEVELS_PER_TIER;
            this.breather = level % 10 == 0 && level % 50 != 0;
            float fill = 0.05f + 0.60f * d;
            if (breather) fill *= 0.80f;
            prefillCells = (int) Math.round(64f * fill);
            prefillCells = Math.max(3, Math.min(44, prefillCells));
            int spare = (int) Math.round(8f * (1f - d));
            if (breather) spare += 2;
            spareMoves = spare;
            solutionCap = 26 + (int) (22f * d);
        }

        public String badge() {
            return LevelManager.badgeForTier(tier);
        }

        /** One-line summary for the debug difficulty-curve log. */
        public String describe() {
            return "d=" + String.format(Locale.US, "%.3f", d) + " tier=" + tier + (breather ? " BREATHER" : "") + " " +
                "prefill=" + prefillCells + "/64 (" + (prefillCells * 100 / 64) + "%) spare=+" + spareMoves + " cap=" + solutionCap + " " +
                "badge='" + badge() + "'";
        }
    }

    // -------------------------------------------------------------- generation

    /** Generate level [level] (1-based). Deterministic; always solvable. */
    public static LevelDef generate(int level) {
        if (level < 1 || level > MAX_LEVEL) throw new IllegalArgumentException("level " + level + " out of range");
        Params p = new Params(level);
        long seed = seedFor(level);
        LevelDef fallback = null;

        for (int attempt = 0; attempt < 10; attempt++) {
            Random rng = new Random(seed + attempt * 1000003L);
            Candidate cand = construct(level, p, rng);
            if (cand == null) continue;
            if (!replayVerify(cand)) continue;   // paranoia: never expected to fail
            LevelDef def = toDef(level, p, cand, false);
            if (new Solver(def, nodeBudget(p.tier)).solve()) {
                return toDef(level, p, cand, true);
            }
            // DFS could not find the (known-good) solution within its node
            // budget — keep the replay-verified level as a fallback and retry
            // with a bumped seed; if all retries fail we ship the fallback.
            if (fallback == null) fallback = def;
        }
        return fallback != null ? fallback : trivialLevel(level, p);
    }

    /** DFS verification node budget: grows slowly with the tier, stays fast. */
    private static int nodeBudget(int tier) {
        return 2500 + tier * 150;
    }

    // ----------------------------------------------------------- construction

    private static final class Candidate {
        public final int[] cells;
        public final int goalType;
        public final int goalCount;
        public final int goalType2;
        public final int goalCount2;
        public final int[] queue;
        public final int solutionMoves;
        public final int moveLimit;
        public final int parMoves;
        /** Recorded (piece, position) of the solution, for exact replay. */
        public final int[] solutionPieces; // packed (shapeId shl 8) or color
        public final int[] solutionPos;    // r * 8 + c

        public Candidate(int[] cells, int goalType, int goalCount, int goalType2, int goalCount2,
                         int[] queue, int solutionMoves, int moveLimit, int parMoves,
                         int[] solutionPieces, int[] solutionPos) {
            this.cells = cells;
            this.goalType = goalType;
            this.goalCount = goalCount;
            this.goalType2 = goalType2;
            this.goalCount2 = goalCount2;
            this.queue = queue;
            this.solutionMoves = solutionMoves;
            this.moveLimit = moveLimit;
            this.parMoves = parMoves;
            this.solutionPieces = solutionPieces;
            this.solutionPos = solutionPos;
        }
    }

    private static Candidate construct(int level, Params p, Random rng) {
        Board board = new Board();
        boolean[] rows = new boolean[8];
        boolean[] cols = new boolean[8];

        // ---- phase 1: warm-up — build the pre-filled start board.
        int guard = 0;
        while (countFilled(board) < p.prefillCells && guard++ < 44) {
            Piece piece = randomPiece(rng, p);
            int bestR = -1; int bestC = -1; float bestH = -1f;
            int anyR = -1; int anyC = -1;
            for (int r = 0; r <= 8 - piece.shape.rows; r++) for (int c = 0; c <= 8 - piece.shape.cols; c++) {
                if (!board.canPlace(piece, r, c)) continue;
                if (anyR < 0) { anyR = r; anyC = c; }
                if (board.wouldClearLines(piece, r, c, rows, cols) > 0) continue; // keep prefill intact
                float h = adjacency(board, piece, r, c) + rng.nextFloat() * 2.5f;
                if (h > bestH) { bestH = h; bestR = r; bestC = c; }
            }
            int r = bestR >= 0 ? bestR : anyR;
            if (r < 0) break; // board is genuinely full — accept what we have
            int c0 = bestR >= 0 ? bestC : anyC;
            board.place(piece, r, c0);
            if (board.findFullLines() > 0) board.applyClears(1);
        }
        if (countFilled(board) < 3) { trace("L" + level + ": warm-up underfilled (" + countFilled(board) + ")"); return null; }

        // ---- phase 2: goals + special blocks.
        int goalType = pickGoalType(p, rng, -1);
        int goalType2 = rng.nextFloat() < p.getMixedChance() ? pickGoalType(p, rng, goalType) : -1;
        boolean wantStones = goalType == Goal.STONES || goalType2 == Goal.STONES;
        boolean wantTargets = goalType == Goal.TARGETS || goalType2 == Goal.TARGETS;

        int stoneCount = wantStones ? (2 + (int) (6f * p.d) + rng.nextInt(2)) : (p.isStonesAllowed() && rng.nextBoolean() ? (1 + (int) (3f * p.d)) : 0);
        int iceCount = p.isIceAllowed() ? (1 + (int) (5f * p.d) + rng.nextInt(2)) : 0;
        int targetCount = wantTargets ? (2 + (int) (3f * p.d) + rng.nextInt(2)) : 0;
        int lockedCount = p.isLockedAllowed() ? (1 + (int) (5f * p.d)) : 0;

        if (wantStones && convertSpecials(board, Cell.TYPE_STONE, stoneCount, rng) < 1) {
            trace("L" + level + ": no stone could be placed"); return null;
        }
        if (wantTargets && convertSpecials(board, Cell.TYPE_TARGET, targetCount, rng) < 1) {
            trace("L" + level + ": no target could be placed"); return null;
        }
        convertSpecials(board, Cell.TYPE_ICE, iceCount, rng);
        convertSpecials(board, Cell.TYPE_LOCKED, lockedCount, rng);

        // The level's START board: everything built so far, BEFORE the
        // solution simulation mutates it. replayVerify replays the recorded
        // solution from this exact state.
        int[] startCells = board.cells.clone();

        // Objective targets the solution phase must reach.
        int linesTarget = wantLines(goalType, goalType2) ? (1 + (int) (4f * p.d) + rng.nextInt(2)) : 0;
        int scoreTarget = wantScore(goalType, goalType2) ? 25 * ((300 + level * 3 + rng.nextInt(200)) / 25) : 0;
        int targetLinesTarget = wantTargetsGoals(goalType, goalType2) ? (int) Math.min(1 + (int) (2f * p.d), countTypeIn(board.cells, Cell.TYPE_TARGET)) : 0;

        // ---- phase 3: solution simulation with REAL tray mechanics.
        int combo = 0;
        int linesCleared = 0;
        int stonesBroken = 0;
        int targetsCleared = 0;
        int score = 0;
        int moves = 0;
        List<Integer> queueSpecs = new ArrayList<>();
        List<Integer> solutionPieces = new ArrayList<>();
        List<Integer> solutionPos = new ArrayList<>();

        Piece[] tray = new Piece[3];
        boolean[] used = new boolean[3];
        Piece[] chunk = drawChunk(board, rng, p);
        if (chunk == null) return null;
        for (int i = 0; i < 3; i++) { tray[i] = chunk[i]; used[i] = false; queueSpecs.add(packPiece(chunk[i])); }

        while (moves < p.solutionCap) {
            if (objectiveMet(goalType, goalType2, linesTarget, scoreTarget, targetLinesTarget,
                    linesCleared, score, targetsCleared, board)) break;
            // Deterministic best move among the unused tray pieces.
            float bestH = -1f; int bestSlot = -1; int bestPos = -1;
            for (int slot = 0; slot < 3; slot++) {
                if (used[slot]) continue;
                Piece piece = tray[slot];
                if (piece == null) continue;
                for (int r = 0; r <= 8 - piece.shape.rows; r++) for (int c = 0; c <= 8 - piece.shape.cols; c++) {
                    if (!board.canPlace(piece, r, c)) continue;
                    float h = moveHeuristic(board, piece, r, c, wantStones, wantTargets, rows, cols);
                    if (h > bestH) { bestH = h; bestSlot = slot; bestPos = r * 8 + c; }
                }
            }
            if (bestSlot < 0) {
                trace("L" + level + ": sim stuck at move " + moves);
                return null;
            }

            Piece piece = tray[bestSlot];
            board.place(piece, bestPos / 8, bestPos % 8);
            used[bestSlot] = true;
            solutionPieces.add(packPiece(piece));
            solutionPos.add(bestPos);
            moves++;
            score += piece.shape.size;
            if (board.findFullLines() > 0) {
                combo++;
                board.applyClears(combo);
                Board.ClearResult clr = board.lastClear;
                score += ScoreManager.clearPoints(clr.clearedCount, clr.lines, combo);
                linesCleared += clr.lines;
                stonesBroken += clr.stoneCount;
                targetsCleared += clr.targetLines;
            } else combo = 0;

            if (used[0] && used[1] && used[2]) {
                chunk = drawChunk(board, rng, p);
                if (chunk == null) return null;
                for (int i = 0; i < 3; i++) { tray[i] = chunk[i]; used[i] = false; queueSpecs.add(packPiece(chunk[i])); }
            }
        }

        if (!objectiveMet(goalType, goalType2, linesTarget, scoreTarget, targetLinesTarget,
                linesCleared, score, targetsCleared, board)
        ) {
            trace("L" + level + ": objective not met in " + moves + " moves (targets: lines=" + linesCleared + "/" + linesTarget + " " +
                "score=" + score + "/" + scoreTarget + " targetLines=" + targetsCleared + "/" + targetLinesTarget + " stones=" + board.countStones() + ")");
            return null;
        }
        if (moves == 0) { trace("L" + level + ": zero moves"); return null; }

        // Measured goal counts = exactly what the recorded solution achieves.
        int totalStones = stonesBroken + board.countStones(); // = all stones placed
        int goalCount = whenInt(goalType, linesCleared, totalStones, score, targetsCleared);
        int goalCount2 = goalType2 < 0 ? 0 : whenInt(goalType2, linesCleared, totalStones, score, targetsCleared);
        if (goalCount <= 0 || (goalType2 >= 0 && goalCount2 <= 0)) {
            trace("L" + level + ": empty goal (" + goalCount + " / " + goalCount2 + ")");
            return null;
        }

        // ---- phase 4: piece queue — the recorded chunks first, then
        //      deterministic padding so the tray always has enough pieces for
        //      the move limit (spare moves need spare pieces).
        int moveLimit = moves + p.spareMoves;
        int qLen = (((moveLimit + 2) / 3) * 3);
        if (qLen < 3) qLen = 3;
        while (queueSpecs.size() < qLen) queueSpecs.add(packPiece(randomPiece(rng, p)));

        return new Candidate(
            startCells, goalType, goalCount, goalType2, goalCount2,
            toIntArray(queueSpecs), moves, moveLimit, moves,
            toIntArray(solutionPieces), toIntArray(solutionPos)        );
    }

    private static int whenInt(int goalType, int linesCleared, int totalStones, int score, int targetsCleared) {
        switch (goalType) {
            case Goal.LINES:
                return linesCleared;
            case Goal.STONES:
                return totalStones;
            case Goal.SCORE:
                return score;
            default:
                return targetsCleared;
        }
    }

    private static int[] toIntArray(List<Integer> list) {
        int[] arr = new int[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        return arr;
    }

    private static boolean wantLines(int g1, int g2) { return g1 == Goal.LINES || g2 == Goal.LINES; }
    private static boolean wantScore(int g1, int g2) { return g1 == Goal.SCORE || g2 == Goal.SCORE; }
    private static boolean wantStonesGoal(int g1, int g2) { return g1 == Goal.STONES || g2 == Goal.STONES; }
    private static boolean wantTargetsGoals(int g1, int g2) { return g1 == Goal.TARGETS || g2 == Goal.TARGETS; }

    /** True when every active objective of the level is satisfied. */
    private static boolean objectiveMet(
        int goalType, int goalType2,
        int linesTarget, int scoreTarget, int targetLinesTarget,
        int lines, int score, int targets, Board board    ) {
        if (wantLines(goalType, goalType2) && lines < linesTarget) return false;
        if (wantScore(goalType, goalType2) && score < scoreTarget) return false;
        if (wantTargetsGoals(goalType, goalType2) && targets < targetLinesTarget) return false;
        if (wantStonesGoal(goalType, goalType2) && board.countStones() > 0) return false;
        return true;
    }

    private static int pickGoalType(Params p, Random rng, int exclude) {
        // Available goals grow with the feature-unlock levels; weights keep
        // LINES/SCORE the backbone and STONES/TARGETS the spice.
        List<Integer> types = new ArrayList<>();
        List<Float> weights = new ArrayList<>();
        types.add(Goal.LINES); weights.add(5f);
        types.add(Goal.SCORE); weights.add(3f);
        if (p.isStonesAllowed()) { types.add(Goal.STONES); weights.add(2f); }
        if (p.isTargetsAllowed()) { types.add(Goal.TARGETS); weights.add(2f); }
        float total = 0f;
        for (int i = 0; i < types.size(); i++) if (types.get(i) != exclude) total += weights.get(i);
        float roll = rng.nextFloat() * total;
        for (int i = 0; i < types.size(); i++) {
            if (types.get(i) == exclude) continue;
            roll -= weights.get(i);
            if (roll <= 0f) return types.get(i);
        }
        for (int i = types.size() - 1; i >= 0; i--) if (types.get(i) != exclude) return types.get(i);
        return -1;
    }

    /** Converts up to [count] normal cells into [type]; returns how many placed. */
    private static int convertSpecials(Board board, int type, int count, Random rng) {
        int placed = 0;
        int guard = 0;
        while (placed < count && guard++ < 200) {
            int idx = rng.nextInt(64);
            if (Cell.type(board.cells[idx]) != Cell.TYPE_NORMAL) continue;
            board.cells[idx] = type == Cell.TYPE_STONE ? Cell.stone()
                : type == Cell.TYPE_TARGET ? Cell.target()
                : type == Cell.TYPE_LOCKED ? Cell.locked()
                : Cell.ice(Cell.color(board.cells[idx]));
            placed++;
        }
        return placed;
    }

    // ------------------------------------------------- shared move evaluator

    /**
     * THE deterministic placement evaluator. Both the solution simulation and
     * the DFS solver pick the strictly-maximal heuristic value iterating tray
     * slots in order then positions row-major — with the same inputs they
     * always agree, so the solver's greedy path is exactly the recorded
     * solution. NEVER reads rng.
     */
    public static float moveHeuristic(
        Board board, Piece piece, int r0, int c0,
        boolean wantStones, boolean wantTargets,
        boolean[] rows, boolean[] cols    ) {
        int clear = board.wouldClearLines(piece, r0, c0, rows, cols);
        if (clear < 0) clear = 0;
        float h = clear * 40f;

        // Line-completion pull: reward bringing touched rows/cols closer to
        // full (cubic in the fill ratio, so 7/8 lines are worth far more
        // than scattered cells). This is what makes greedy play actually
        // finish lines instead of building blobs.
        int[] cs = piece.shape.cells;
        float pull = 0f;
        for (int k = 0; k < piece.shape.rows; k++) {
            int filled = lineFilledCount(board, r0 + k, true);
            int i = 0;
            while (i < cs.length) { if (cs[i] == k) filled++; i += 2; }
            if (filled > 8) filled = 8;
            pull += (float) Math.pow((float) filled / 8f, 3);
        }
        for (int k = 0; k < piece.shape.cols; k++) {
            int filled = lineFilledCount(board, c0 + k, false);
            int i = 0;
            while (i < cs.length) { if (cs[i + 1] == k) filled++; i += 2; }
            if (filled > 8) filled = 8;
            pull += (float) Math.pow((float) filled / 8f, 3);
        }
        h += pull * 7f;
        h += adjacency(board, piece, r0, c0) * 1.0f;
        if (wantStones) h += nextToStoneCount(board, piece, r0, c0) * 5f;
        if (wantTargets && touchesTargetLine(board, piece, r0, c0, rows, cols)) h += 12f;
        return h;
    }

    /** Filled (line-completing) cells in one row (rowWise) or column. */
    private static int lineFilledCount(Board board, int line, boolean rowWise) {
        int n = 0;
        for (int k = 0; k < 8; k++) {
            int v = rowWise ? board.cells[line * 8 + k] : board.cells[k * 8 + line];
            if (v != Cell.EMPTY && Cell.type(v) != Cell.TYPE_STONE && Cell.type(v) != Cell.TYPE_LOCKED) n++;
        }
        return n;
    }

    // ------------------------------------------------------------- verification

    /** Exact replay of the recorded solution through the real mechanics. */
    private static boolean replayVerify(Candidate cand) {
        Board board = new Board();
        System.arraycopy(cand.cells, 0, board.cells, 0, 64);
        int combo = 0;
        int lines = 0; int stones = 0; int targets = 0; int score = 0;
        for (int m = 0; m < cand.solutionMoves; m++) {
            int packed = cand.solutionPieces[m];
            Piece piece = new Piece(packed >> 8, packed & 0xFF);
            int pos = cand.solutionPos[m];
            if (!board.canPlace(piece, pos / 8, pos % 8)) return false;
            board.place(piece, pos / 8, pos % 8);
            score += piece.shape.size;
            if (board.findFullLines() > 0) {
                combo++;
                board.applyClears(combo);
                Board.ClearResult clr = board.lastClear;
                score += ScoreManager.clearPoints(clr.clearedCount, clr.lines, combo);
                lines += clr.lines;
                stones += clr.stoneCount;
                targets += clr.targetLines;
            } else combo = 0;
        }
        return Goal.isReached(cand.goalType, lines, stones, score, targets, cand.goalCount) &&
            (cand.goalType2 < 0 || Goal.isReached(cand.goalType2, lines, stones, score, targets, cand.goalCount2));
    }

    private static LevelDef toDef(int level, Params p, Candidate cand, boolean dfsVerified) {
        return new LevelDef(
            level - 1, cand.cells, cand.goalType, cand.goalCount, cand.moveLimit, cand.parMoves,
            cand.goalType2, cand.goalCount2, cand.queue, cand.solutionMoves, cand.moveLimit - cand.solutionMoves, p.tier, dfsVerified        );
    }

    /** Absolute last resort (never expected): a guaranteed-solvable level.
     *  Eight singletons fill one row, the ninth is a spare. */
    static LevelDef trivialLevel(int level, Params p) {
        Random rng = new Random(seedFor(level) + 999983L);
        int[] cells = new int[64];
        int[] queue = new int[9];
        for (int i = 0; i < 9; i++) queue[i] = packPiece(new Piece(0, rng.nextInt(Cell.TARGET_COLOR)));
        return new LevelDef(level - 1, cells, Goal.LINES, 1, 8, 8, -1, 0, queue, 8, 0, p.tier, false);
    }

    // -------------------------------------------------------------- helpers

    private static int packPiece(Piece piece) {
        return (piece.shapeId << 8) | piece.colorIndex;
    }

    /**
     * Draws a 3-piece tray whose pieces all fit SOMEWHERE on the current
     * board (a couple of cheap retry rolls, then a guaranteed fitting piece
     * is forced in). This keeps the recorded queue playable on nearly-full
     * boards — the player will receive exactly these chunks, so they must
     * never be dead on arrival.
     */
    private static Piece[] drawChunk(Board board, Random rng, Params p) {
        for (int attempt = 0; attempt < 16; attempt++) {
            Piece[] tray = new Piece[] { randomPiece(rng, p), randomPiece(rng, p), randomPiece(rng, p) };
            if (fitsAnywhere(board, tray[0]) && fitsAnywhere(board, tray[1]) && fitsAnywhere(board, tray[2])) return tray;
        }
        // Force: two random pieces + one guaranteed fitting small piece.
        Piece forced = findFittingPiece(board, rng);
        if (forced == null) return null;
        return new Piece[] { forced, randomPiece(rng, p), randomPiece(rng, p) };
    }

    private static boolean fitsAnywhere(Board board, Piece piece) {
        for (int r = 0; r <= 8 - piece.shape.rows; r++) for (int c = 0; c <= 8 - piece.shape.cols; c++) {
            if (board.canPlace(piece, r, c)) return true;
        }
        return false;
    }

    /** Any small shape that still fits (scanned small-to-large, so it works
     *  even on heavily-filled boards). */
    private static Piece findFittingPiece(Board board, Random rng) {
        for (int size = 1; size <= 3; size++) {
            List<ShapeDef> shapes = PieceShapes.bySize(size);
            for (ShapeDef shape : shapes) {
                Piece piece = new Piece(shape.id, rng.nextInt(Cell.TARGET_COLOR));
                if (fitsAnywhere(board, piece)) return piece;
            }
        }
        return null;
    }

    private static int countFilled(Board board) {
        int n = 0;
        for (int v : board.cells) if (v != Cell.EMPTY) n++;
        return n;
    }

    private static int countTypeIn(int[] cells, int type) {
        int n = 0;
        for (int v : cells) if (Cell.type(v) == type) n++;
        return n;
    }

    private static int adjacency(Board board, Piece piece, int r0, int c0) {
        int n = 0;
        int[] cs = piece.shape.cells;
        int i = 0;
        while (i < cs.length) {
            int r = r0 + cs[i]; int c = c0 + cs[i + 1];
            if (r > 0 && board.cells[(r - 1) * 8 + c] != Cell.EMPTY) n++;
            if (r < 7 && board.cells[(r + 1) * 8 + c] != Cell.EMPTY) n++;
            if (c > 0 && board.cells[r * 8 + c - 1] != Cell.EMPTY) n++;
            if (c < 7 && board.cells[r * 8 + c + 1] != Cell.EMPTY) n++;
            i += 2;
        }
        return n;
    }

    private static int nextToStoneCount(Board board, Piece piece, int r0, int c0) {
        int n = 0;
        int[] cs = piece.shape.cells;
        int i = 0;
        while (i < cs.length) {
            int r = r0 + cs[i]; int c = c0 + cs[i + 1];
            if (r > 0 && Cell.type(board.cells[(r - 1) * 8 + c]) == Cell.TYPE_STONE) n++;
            if (r < 7 && Cell.type(board.cells[(r + 1) * 8 + c]) == Cell.TYPE_STONE) n++;
            if (c > 0 && Cell.type(board.cells[r * 8 + c - 1]) == Cell.TYPE_STONE) n++;
            if (c < 7 && Cell.type(board.cells[r * 8 + c + 1]) == Cell.TYPE_STONE) n++;
            i += 2;
        }
        return n;
    }

    private static boolean touchesTargetLine(Board board, Piece piece, int r0, int c0, boolean[] rows, boolean[] cols) {
        board.wouldClearLines(piece, r0, c0, rows, cols);
        for (int r = 0; r < 8; r++) {
            if (!rows[r]) continue;
            for (int c = 0; c < 8; c++) if (Cell.type(board.cells[r * 8 + c]) == Cell.TYPE_TARGET) return true;
        }
        for (int c = 0; c < 8; c++) {
            if (!cols[c]) continue;
            for (int r = 0; r < 8; r++) if (Cell.type(board.cells[r * 8 + c]) == Cell.TYPE_TARGET) return true;
        }
        return false;
    }

    /**
     * Difficulty-weighted random piece. Small (1-3 cell) pieces dominate the
     * tutorial tiers; 4-5 cell irregular shapes (L, T, S, Z, plus, 3x3
     * square, long 5-line) phase in as the level number grows.
     */
    public static Piece randomPiece(Random rng, Params p) {
        float d = p.d;
        float w1 = 10f - 8f * d;
        float w2 = 12f - 5f * d;
        float w3 = 14f + 2f * d;
        float w4 = p.level >= 15 ? 6f + 10f * d : 0f;
        float w5 = p.level >= 40 ? 3f + 9f * d : 0f;
        float roll = rng.nextFloat() * (w1 + w2 + w3 + w4 + w5);
        int size;
        if (roll < w1) {
            size = 1;
        } else {
            roll -= w1;
            if (roll < w2) {
                size = 2;
            } else {
                roll -= w2;
                if (roll < w3) {
                    size = 3;
                } else {
                    roll -= w3;
                    size = roll < w4 ? 4 : 5;
                }
            }
        }
        List<ShapeDef> shapes = PieceShapes.bySize(size);
        ShapeDef shape = shapes.get(rng.nextInt(shapes.size()));
        return new Piece(shape.id, rng.nextInt(Cell.TARGET_COLOR)); // colors 0..6
    }

    /**
     * DFS solver with a node limit. Explores placements of the level's fixed
     * piece queue — delivered in trays of 3, exactly like the real game — in
     * [moveHeuristic] order (identical to the simulation's, so the greedy
     * path is the recorded solution) and reports whether the goal can be
     * reached within the move limit. On dead ends it backtracks and tries
     * lower-ranked placements, bounded by the node budget.
     */
    public static final class Solver {

        private final LevelDef def;
        private final Board board = new Board();
        private int budget;
        private final float[] candH = new float[192];
        private final int[] candSlot = new int[192];
        private final int[] candPos = new int[192];
        private final boolean[] candTried = new boolean[192];
        private final boolean[] rows = new boolean[8];
        private final boolean[] cols = new boolean[8];
        private final boolean wantStones;
        private final boolean wantTargets;

        public Solver(LevelDef def, int nodeLimit) {
            this.def = def;
            this.budget = nodeLimit;
            this.wantStones = def.goalType == Goal.STONES || def.goalType2 == Goal.STONES;
            this.wantTargets = def.goalType == Goal.TARGETS || def.goalType2 == Goal.TARGETS;
        }

        public boolean solve() {
            System.arraycopy(def.cells, 0, board.cells, 0, 64);
            if (def.queue.length < 3) return false;
            return search(0, 0, 0, 0, 0, 0, 0, def.moveLimit);
        }

        /** chunk = start of the current 3-piece tray, usedMask = slots used. */
        private boolean search(
            int chunk, int usedMask, int combo, int score, int lines, int stones, int targets, int movesLeft        ) {
            if (goalMet(lines, stones, score, targets)) return true;
            if (movesLeft == 0 || budget <= 0) return false;
            if (chunk + 2 >= def.queue.length) return false; // queue exhausted
            budget--;

            int n = 0;
            for (int slot = 0; slot < 3; slot++) {
                if ((usedMask & (1 << slot)) != 0) continue;
                int packed = def.queue[chunk + slot];
                Piece piece = new Piece(packed >> 8, packed & 0xFF);
                for (int r = 0; r <= 8 - piece.shape.rows; r++) for (int c = 0; c <= 8 - piece.shape.cols; c++) {
                    if (!board.canPlace(piece, r, c)) continue;
                    candH[n] = moveHeuristic(board, piece, r, c, wantStones, wantTargets, rows, cols);
                    candSlot[n] = slot; candPos[n] = r * 8 + c; n++;
                }
            }
            if (n == 0) return false;
            java.util.Arrays.fill(candTried, 0, n, false);

            // Try children in heuristic order — the first is the simulation's
            // recorded move; deeper nodes explore fewer alternatives.
            int tried = 0;
            int maxTry = (movesLeft >= def.moveLimit - 1) ? 6 : 2;
            while (tried < maxTry) {
                int best = -1;
                for (int i = 0; i < n; i++) {
                    if (candTried[i]) continue;
                    if (best < 0 || candH[i] > candH[best]) best = i;
                }
                if (best < 0) break;
                candTried[best] = true;
                tried++;

                int slot = candSlot[best];
                int pos = candPos[best];
                int packed = def.queue[chunk + slot];
                Piece piece = new Piece(packed >> 8, packed & 0xFF);

                int[] snap = board.cells.clone();
                board.place(piece, pos / 8, pos % 8);
                int c2 = combo;
                int s2 = score + piece.shape.size;
                int l2 = lines;
                int st2 = stones;
                int t2 = targets;
                if (board.findFullLines() > 0) {
                    c2++;
                    board.applyClears(c2);
                    Board.ClearResult clr = board.lastClear;
                    s2 += ScoreManager.clearPoints(clr.clearedCount, clr.lines, c2);
                    l2 += clr.lines;
                    st2 += clr.stoneCount;
                    t2 += clr.targetLines;
                } else c2 = 0;

                int bit = 1 << slot;
                boolean fullChunk = (usedMask | bit) == 0b111;
                int chunk2 = fullChunk ? chunk + 3 : chunk;
                int mask2 = fullChunk ? 0 : (usedMask | bit);

                if (search(chunk2, mask2, c2, s2, l2, st2, t2, movesLeft - 1)) return true;
                board.restore(snap);
            }
            return false;
        }

        private boolean goalMet(int lines, int stones, int score, int targets) {
            if (!Goal.isReached(def.goalType, lines, stones, score, targets, def.goalCount)) return false;
            if (def.goalType2 >= 0 && !Goal.isReached(def.goalType2, lines, stones, score, targets, def.goalCount2)) return false;
            return true;
        }
    }
}
