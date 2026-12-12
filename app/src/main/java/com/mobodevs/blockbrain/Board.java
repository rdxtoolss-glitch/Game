package com.mobodevs.blockbrain;

/**
 * Pure game-logic 8x8 board: placement checks, line detection, line clearing
 * (including the stone / ice / target special rules) and (de)serialization
 * for the Endless autosave. The class reuses scratch arrays so it never
 * allocates during the frame loop.
 */
public class Board {

    public final int[] cells = new int[64];

    // Scratch buffers reused by findFullLines / applyClears / wouldClearLines.
    private final boolean[] rowFull = new boolean[8];
    private final boolean[] colFull = new boolean[8];
    private final boolean[] lineMask = new boolean[64];
    private final int[] rowFilled = new int[8];
    private final int[] colFilled = new int[8];
    private final boolean[] rowHasStone = new boolean[8];
    private final boolean[] colHasStone = new boolean[8];

    /** Result of the last applyClears() — read by GameView to spawn effects. */
    public final ClearResult lastClear = new ClearResult();

    public Board() {
    }

    public void reset() {
        java.util.Arrays.fill(cells, 0);
    }

    public int get(int r, int c) {
        return cells[r * 8 + c];
    }

    public void set(int r, int c, int v) {
        cells[r * 8 + c] = v;
    }

    public boolean canPlace(Piece piece, int r0, int c0) {
        if (r0 < 0 || c0 < 0 || r0 + piece.shape.rows > 8 || c0 + piece.shape.cols > 8) return false;
        int[] cs = piece.shape.cells;
        int i = 0;
        while (i < cs.length) {
            if (cells[(r0 + cs[i]) * 8 + (c0 + cs[i + 1])] != Cell.EMPTY) return false;
            i += 2;
        }
        return true;
    }

    public void place(Piece piece, int r0, int c0) {
        int[] cs = piece.shape.cells;
        int i = 0;
        while (i < cs.length) {
            set(r0 + cs[i], c0 + cs[i + 1], Cell.normal(piece.colorIndex));
            i += 2;
        }
    }

    /** Number of filled (non-stone, non-locked) cells in every row/column;
     *  stones and locked cells can never complete a line themselves. */
    private void recomputeFillCounts() {
        java.util.Arrays.fill(rowHasStone, false);
        java.util.Arrays.fill(colHasStone, false);
        for (int r = 0; r < 8; r++) {
            int n = 0;
            for (int c = 0; c < 8; c++) {
                int v = cells[r * 8 + c];
                if (v != Cell.EMPTY) {
                    if (Cell.type(v) == Cell.TYPE_STONE) rowHasStone[r] = true;
                    else if (Cell.type(v) != Cell.TYPE_LOCKED) n++;
                }
            }
            rowFilled[r] = n;
        }
        for (int c = 0; c < 8; c++) {
            int n = 0;
            for (int r = 0; r < 8; r++) {
                int v = cells[r * 8 + c];
                if (v != Cell.EMPTY) {
                    if (Cell.type(v) == Cell.TYPE_STONE) colHasStone[c] = true;
                    else if (Cell.type(v) != Cell.TYPE_LOCKED) n++;
                }
            }
            colFilled[c] = n;
        }
    }

    /**
     * How many lines would complete if [piece] was dropped at (r0,c0)?
     * Fills [outRows]/[outCols] with the affected lines (for the preview glow).
     * Returns the total line count, or -1 if the placement is illegal.
     */
    public int wouldClearLines(Piece piece, int r0, int c0, boolean[] outRows, boolean[] outCols) {
        if (!canPlace(piece, r0, c0)) return -1;
        recomputeFillCounts();
        java.util.Arrays.fill(outRows, false);
        java.util.Arrays.fill(outCols, false);
        int[] cs = piece.shape.cells;
        int i = 0;
        while (i < cs.length) {
            int r = r0 + cs[i];
            int c = c0 + cs[i + 1];
            rowFilled[r]++;
            colFilled[c]++;
            i += 2;
        }
        int count = 0;
        for (int r = 0; r < 8; r++) if (!rowHasStone[r] && rowFilled[r] == 8) { outRows[r] = true; count++; }
        for (int c = 0; c < 8; c++) if (!colHasStone[c] && colFilled[c] == 8) { outCols[c] = true; count++; }
        // restore counts (only the touched lines were modified)
        i = 0;
        while (i < cs.length) {
            rowFilled[r0 + cs[i]]--;
            colFilled[c0 + cs[i + 1]]--;
            i += 2;
        }
        return count;
    }

    /** Fills rowFull/colFull; returns the number of complete lines (rows + cols). */
    public int findFullLines() {
        int count = 0;
        for (int r = 0; r < 8; r++) {
            boolean full = true;
            for (int c = 0; c < 8; c++) {
                if (!Cell.blocksLine(cells[r * 8 + c])) { full = false; break; }
            }
            rowFull[r] = full;
            if (full) count++;
        }
        for (int c = 0; c < 8; c++) {
            boolean full = true;
            for (int r = 0; r < 8; r++) {
                if (!Cell.blocksLine(cells[r * 8 + c])) { full = false; break; }
            }
            colFull[c] = full;
            if (full) count++;
        }
        return count;
    }

    /**
     * Clears every complete line found by findFullLines. Rules:
     *  - NORMAL and TARGET cells vanish,
     *  - ICE cells lose one shell layer and remain as NORMAL blocks,
     *  - STONE cells are never inside a complete line (they don't complete lines)
     *    but are destroyed when orthogonally adjacent to a clearing line,
     *  - LOCKED cells (puzzle levels) pop when the clear happens on a combo
     *    of x2 or higher (combo counts the ongoing clear streak).
     *
     * A snapshot of the pre-clear visuals of every affected cell is stored in
     * ClearResult so the renderer can animate cells "vanishing" after the
     * board state has already moved on.
     */
    public void applyClears(int combo) {
        ClearResult res = lastClear;
        res.reset();
        java.util.Arrays.fill(lineMask, false);

        int lines = 0;
        for (int r = 0; r < 8; r++) if (rowFull[r]) {
            lines++;
            for (int c = 0; c < 8; c++) lineMask[r * 8 + c] = true;
            res.rowsCleared[r] = true;
            if (rowHasTarget(r)) res.targetLines++;
        }
        for (int c = 0; c < 8; c++) if (colFull[c]) {
            lines++;
            for (int r = 0; r < 8; r++) lineMask[r * 8 + c] = true;
            res.colsCleared[c] = true;
            if (colHasTarget(c)) res.targetLines++;
        }
        res.lines = lines;

        // Pre-clear snapshot of every cell inside a clearing line.
        for (int i = 0; i < 64; i++) {
            if (!lineMask[i]) continue;
            int v = cells[i];
            if (Cell.type(v) == Cell.TYPE_NORMAL || Cell.type(v) == Cell.TYPE_TARGET) {
                res.addPre(i / 8, i % 8, Cell.color(v), true);
                res.addCleared(i / 8, i % 8, Cell.color(v));
            } else if (Cell.type(v) == Cell.TYPE_ICE) {
                res.addPre(i / 8, i % 8, Cell.color(v), false);
                res.addIce(i / 8, i % 8, Cell.color(v));
            }
        }

        // Apply the clear.
        for (int i = 0; i < 64; i++) {
            if (!lineMask[i]) continue;
            int v = cells[i];
            if (Cell.type(v) == Cell.TYPE_NORMAL || Cell.type(v) == Cell.TYPE_TARGET) cells[i] = Cell.EMPTY;
            else if (Cell.type(v) == Cell.TYPE_ICE) cells[i] = Cell.normal(Cell.color(v));
        }

        // Stones break when an adjacent line clears (orthogonal neighbours).
        for (int i = 0; i < 64; i++) {
            if (Cell.type(cells[i]) != Cell.TYPE_STONE) continue;
            int r = i / 8;
            int c = i % 8;
            boolean adjacentClear =
                (r > 0 && lineMask[i - 8]) || (r < 7 && lineMask[i + 8]) ||
                (c > 0 && lineMask[i - 1]) || (c < 7 && lineMask[i + 1]);
            if (adjacentClear) {
                res.addPre(r, c, -1, true); // color -1 = stone (gray)
                res.addStone(r, c);
                cells[i] = Cell.EMPTY;
            }
        }

        // Locked blocks (puzzle levels) pop while the player is on a combo.
        if (combo >= 2) {
            for (int i = 0; i < 64; i++) {
                if (Cell.type(cells[i]) != Cell.TYPE_LOCKED) continue;
                res.addPre(i / 8, i % 8, -1, true);
                res.addLocked(i / 8, i % 8);
                cells[i] = Cell.EMPTY;
            }
        }
    }

    public void applyClears() {
        applyClears(1);
    }

    private boolean rowHasTarget(int r) {
        for (int c = 0; c < 8; c++) if (Cell.type(cells[r * 8 + c]) == Cell.TYPE_TARGET) return true;
        return false;
    }

    private boolean colHasTarget(int c) {
        for (int r = 0; r < 8; r++) if (Cell.type(cells[r * 8 + c]) == Cell.TYPE_TARGET) return true;
        return false;
    }

    public int countStones() {
        int n = 0;
        for (int v : cells) if (Cell.type(v) == Cell.TYPE_STONE) n++;
        return n;
    }

    public int countType(int type) {
        int n = 0;
        for (int v : cells) if (Cell.type(v) == type) n++;
        return n;
    }

    /** Copies this board's cells (for undo snapshots). */
    public int[] snapshot() {
        return cells.clone();
    }

    public void restore(int[] saved) {
        System.arraycopy(saved, 0, cells, 0, 64);
    }

    /** Compact hex serialization: 2 chars per cell = 128 chars. */
    public String serialize() {
        String hex = "0123456789ABCDEF";
        StringBuilder sb = new StringBuilder(128);
        for (int v : cells) {
            sb.append(hex.charAt((v >> 4) & 0x0F)).append(hex.charAt(v & 0x0F));
        }
        return sb.toString();
    }

    public boolean deserialize(String s) {
        if (s == null || s.length() < 128) return false;
        for (int i = 0; i < 64; i++) {
            cells[i] = (hexVal(s.charAt(i * 2)) << 4) | hexVal(s.charAt(i * 2 + 1));
        }
        return true;
    }

    private int hexVal(char ch) {
        if (ch >= '0' && ch <= '9') return ch - '0';
        if (ch >= 'A' && ch <= 'F') return ch - 'A' + 10;
        return 0;
    }

    /** Everything the renderer / scoring needs to know about one clear event. */
    public static class ClearResult {
        public int lines;
        public int targetLines;
        public int clearedCount;
        public int iceCount;
        public int stoneCount;
        public int lockedCount;

        public final int[] clearedR = new int[64];
        public final int[] clearedC = new int[64];
        public final int[] clearedColor = new int[64];
        public final int[] iceR = new int[64];
        public final int[] iceC = new int[64];
        public final int[] iceColor = new int[64];
        public final int[] stoneR = new int[64];
        public final int[] stoneC = new int[64];
        public final int[] lockedR = new int[64];
        public final int[] lockedC = new int[64];

        /** Pre-clear visual snapshot: (row, col, colorIndex or -1 for stone, vanish?). */
        public int preCount;
        public final int[] preR = new int[96];
        public final int[] preC = new int[96];
        public final int[] preColor = new int[96];
        public final boolean[] preVanish = new boolean[96];
        public final boolean[] rowsCleared = new boolean[8];
        public final boolean[] colsCleared = new boolean[8];

        public void reset() {
            lines = 0; targetLines = 0; clearedCount = 0; iceCount = 0; stoneCount = 0;
            lockedCount = 0; preCount = 0;
            java.util.Arrays.fill(rowsCleared, false);
            java.util.Arrays.fill(colsCleared, false);
        }

        public void addCleared(int r, int c, int color) {
            clearedR[clearedCount] = r; clearedC[clearedCount] = c; clearedColor[clearedCount] = color;
            clearedCount++;
        }

        public void addIce(int r, int c, int color) {
            iceR[iceCount] = r; iceC[iceCount] = c; iceColor[iceCount] = color;
            iceCount++;
        }

        public void addStone(int r, int c) {
            stoneR[stoneCount] = r; stoneC[stoneCount] = c;
            stoneCount++;
        }

        public void addLocked(int r, int c) {
            lockedR[lockedCount] = r; lockedC[lockedCount] = c;
            lockedCount++;
        }

        public void addPre(int r, int c, int color, boolean vanish) {
            if (preCount >= 96) return;
            preR[preCount] = r; preC[preCount] = c; preColor[preCount] = color; preVanish[preCount] = vanish;
            preCount++;
        }
    }
}
