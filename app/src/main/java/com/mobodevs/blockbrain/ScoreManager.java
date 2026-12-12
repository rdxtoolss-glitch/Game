package com.mobodevs.blockbrain;

/**
 * Score tracking + the scoring formulas. The formulas live here so the
 * LevelManager solver can simulate EXACTLY the same numbers the real game
 * produces.
 */
public class ScoreManager {

    private final Prefs prefs;

    private int score;
    private int best;
    private boolean newBestThisRun;

    public ScoreManager(Prefs prefs) {
        this.prefs = prefs;
    }

    public int getScore() {
        return score;
    }

    public int getBest() {
        return best;
    }

    public boolean getNewBestThisRun() {
        return newBestThisRun;
    }

    public void reset() {
        score = 0;
        best = prefs.getHighScore();
        newBestThisRun = false;
    }

    /** Used by Undo and the endless autosave to restore an exact score. */
    public void restoreScore(int value) {
        score = value;
        checkBest();
    }

    /** Dropping a piece scores 1 point per cell. */
    public int onPlace(int cellsPlaced) {
        score += cellsPlaced;
        checkBest();
        return cellsPlaced;
    }

    /**
     * Clearing lines scores:
     *   10 per cleared cell
     * + 100 per line
     * + escalating multi-line bonus: (lines-1)^2 * 100   (so 1 line = 0,
     *   2 lines = +100, 3 lines = +400, 4 lines = +900)
     * + combo bonus: 50 per combo step above x1.
     */
    public int onClear(int clearedCells, int lines, int combo) {
        int pts = clearPoints(clearedCells, lines, combo);
        score += pts;
        checkBest();
        return pts;
    }

    /** The bomb power-up scores a modest 5 per destroyed cell (no combos). */
    public int onBomb(int cellsDestroyed) {
        score += cellsDestroyed * 5;
        checkBest();
        return cellsDestroyed * 5;
    }

    private void checkBest() {
        if (score > best) {
            best = score;
            if (!newBestThisRun) newBestThisRun = true;
            prefs.setHighScore(score);
        }
    }

    /** Pure scoring function, shared with the level solver. */
    public static int clearPoints(int clearedCells, int lines, int combo) {
        int pts = clearedCells * 10 + lines * 100;
        if (lines > 1) pts += (lines - 1) * (lines - 1) * 100;
        if (combo > 1) pts += (combo - 1) * 50;
        return pts;
    }
}
