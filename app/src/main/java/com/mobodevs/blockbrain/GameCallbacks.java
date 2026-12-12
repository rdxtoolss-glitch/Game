package com.mobodevs.blockbrain;

/**
 * Flow hooks so monetization (ads / IAP) can be attached later without
 * touching game code. MainActivity assigns a concrete implementation to
 * [GameView] callbacks; every method has a safe empty default.
 */
public interface GameCallbacks {

    /** Called when an Endless run ends (good place for a "continue?" rewarded ad). */
    default void onGameOver(int mode, int score) {
    }

    /** Called when a puzzle level is completed. */
    default void onLevelComplete(int levelIndex, int stars, int movesUsed) {
    }

    /**
     * Called when the player collects a big milestone reward (levels 50, 100,
     * ... 1000). [milestoneLevel] is the 1-based level number; the hook is a
     * good place for a "double rewards" ad offer or analytics.
     */
    default void onMilestoneReward(int milestoneLevel) {
    }

    /** Called when a puzzle level is failed (out of moves or no placement possible). */
    default void onLevelFailed(int levelIndex) {
    }

    /** Called every time a power-up is consumed (rewarded-ad refill hook). */
    default void onPowerUpUsed(int type) {
    }

    /** Called when the player claims the daily reward (offer x2 via ad here). */
    default void onDailyRewardClaimed() {
    }

    /** Called when a game session starts. */
    default void onGameStarted(int mode, int levelIndex) {
    }
}
