package com.mobodevs.blockbrain;

import java.util.LinkedHashMap;
import java.util.Map;

/** Goal types for puzzle levels. */
final class Goal {

    public static final int LINES = 0;    // clear N lines
    public static final int STONES = 1;   // destroy all stone blocks
    public static final int SCORE = 2;    // reach N points within the move limit
    public static final int TARGETS = 3;  // clear N lines that contain gold target blocks

    private Goal() {
    }

    public static String name(int goalType) {
        switch (goalType) {
            case LINES:
                return "LINES";
            case STONES:
                return "STONES";
            case SCORE:
                return "SCORE";
            default:
                return "TARGETS";
        }
    }

    /**
     * THE single win-condition check. Every goal type is compared ONLY
     * against its own counter — never against another goal's progress and
     * never against a transient event (a line clear by itself can never
     * complete a goal). Both the runtime win check in GameSession and the
     * HUD progress display go through these functions, so what the player
     * sees is always the same counter the win check uses.
     */
    public static boolean isReached(
        int goalType, int linesCleared, int stonesBroken, int score, int targetLines, int goalCount    ) {
        switch (goalType) {
            case LINES:
                return linesCleared >= goalCount;
            case STONES:
                return stonesBroken >= goalCount;
            case SCORE:
                return score >= goalCount;
            default:
                return targetLines >= goalCount;
        }
    }

    /** The one progress counter that belongs to [goalType]. */
    public static int progressValue(int goalType, int linesCleared, int stonesBroken, int score, int targetLines) {
        switch (goalType) {
            case LINES:
                return linesCleared;
            case STONES:
                return stonesBroken;
            case SCORE:
                return score;
            default:
                return targetLines;
        }
    }

    public static String textFor(int goalType, int goalCount) {
        switch (goalType) {
            case LINES:
                return "Clear " + goalCount + " line" + (goalCount > 1 ? "s" : "");
            case STONES:
                return "Break all " + goalCount + " stones";
            case SCORE:
                return "Score " + goalCount + " points";
            default:
                return "Clear " + goalCount + " target line" + (goalCount > 1 ? "s" : "");
        }
    }
}

/**
 * One puzzle level. Levels are NOT stored as data — everything is generated
 * deterministically by [LevelGenerator] from the level number and cached
 * (a few at a time) here.
 *
 * `queue` is the level's FIXED piece queue: packed `(shapeId shl 8) or color`
 * entries, consumed 3 at a time by the tray (like the Endless mode's random
 * tray, but always the same pieces in the same order). The first
 * [solutionMoves] entries replay a verified solution; the rest are padding so
 * the tray always has enough pieces for the move limit.
 */
final class LevelDef {

    public final int index;
    public final int[] cells;
    public final int goalType;
    public final int goalCount;
    public final int moveLimit;
    public final int parMoves;
    public final int goalType2;
    public final int goalCount2;
    public final int[] queue;
    public final int solutionMoves;
    public final int spareMoves;
    public final int tier;
    public final boolean dfsVerified;

    public LevelDef(int index, int[] cells, int goalType, int goalCount, int moveLimit, int parMoves) {
        this(index, cells, goalType, goalCount, moveLimit, parMoves, -1, 0, new int[0], 0, 0, 0, false);
    }

    public LevelDef(
        int index, int[] cells, int goalType, int goalCount, int moveLimit, int parMoves,
        int goalType2, int goalCount2, int[] queue, int solutionMoves, int spareMoves, int tier, boolean dfsVerified    ) {
        this.index = index;
        this.cells = cells;
        this.goalType = goalType;
        this.goalCount = goalCount;
        this.moveLimit = moveLimit;
        this.parMoves = parMoves;
        this.goalType2 = goalType2;
        this.goalCount2 = goalCount2;
        this.queue = queue;
        this.solutionMoves = solutionMoves;
        this.spareMoves = spareMoves;
        this.tier = tier;
        this.dfsVerified = dfsVerified;
    }

    public String goalText() {
        String t1 = Goal.textFor(goalType, goalCount);
        return goalType2 < 0 ? t1 : t1 + "  +  " + Goal.textFor(goalType2, goalCount2);
    }

    /** True when this level has two objectives at once. */
    public boolean isMixed() {
        return goalType2 >= 0;
    }
}

/**
 * Cache + facade in front of [LevelGenerator]. Levels are generated LAZILY —
 * only the level being played and (async) the next one — and only the last
 * few are kept, so starting the game never generates 1000 levels.
 */
public final class LevelManager {

    public static final int COUNT = 1000;
    public static final int LEVELS_PER_PAGE = 50;
    public static final int PAGES = COUNT / LEVELS_PER_PAGE;

    private static final LinkedHashMap<Integer, LevelDef> cache =
        new LinkedHashMap<Integer, LevelDef>(8, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, LevelDef> eldest) {
                return size() > 8;
            }
        };

    /** Deterministic level access. [index] is 0-based; the generator's seed
     *  derives from the 1-based level number (level * 7919 + 13). */
    public static synchronized LevelDef level(int index) {
        if (index < 0 || index >= COUNT) throw new IllegalArgumentException("level index " + index + " out of range");
        try {
            LevelDef def = cache.get(index);
            if (def == null) {
                def = LevelGenerator.generate(index + 1);
                cache.put(index, def);
            }
            return def;
        } catch (RuntimeException e) {
            // Never crash the game because of one bad procedural generation.
            // The fallback is built for the REQUESTED index, so progress and
            // stars always stay attached to the right level.
            return LevelGenerator.trivialLevel(index + 1, new LevelGenerator.Params(index + 1));
        }
    }

    /** Already generated (no generation cost if true). */
    public static synchronized LevelDef cached(int index) {
        return (index >= 0 && index < COUNT) ? cache.get(index) : null;
    }

    /** Background warm-up of the NEXT level so "Next Level" feels instant. */
    public static synchronized void pregenerate(int index) {
        if (index >= 0 && index < COUNT && !cache.containsKey(index)) {
            cache.put(index, LevelGenerator.generate(index + 1));
        }
    }

    // ------------------------------------------------------------- milestones

    /** Levels 50, 100, ... 1000 carry a big milestone reward. */
    public static boolean isMilestone(int index) {
        return (index + 1) % 50 == 0;
    }

    /** Milestone ordinal 1..20 for a milestone level index. */
    public static int milestoneNumber(int index) {
        return (index + 1) / 50;
    }

    /** Coins granted by milestone [n] (1..20): 500 at level 50 up to 5250 at 1000. */
    public static int milestoneCoins(int n) {
        return 250 * (clampMilestone(n) + 1);
    }

    /** Power-ups of EACH type granted by milestone [n]: 3 at level 50, growing. */
    public static int milestonePowerUps(int n) {
        return 3 + (clampMilestone(n) - 1) / 2;
    }

    private static int clampMilestone(int n) {
        return Math.max(1, Math.min(PAGES, n));
    }

    /** "Hard" / "Extreme" badge text for a tier (0..19), "" when none. */
    public static String badgeForTier(int tier) {
        if (tier >= 14) return "EXTREME";
        if (tier >= 8) return "HARD";
        return "";
    }
}
