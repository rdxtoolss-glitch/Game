package com.mobodevs.blockbrain;

import android.content.Context;
import android.content.SharedPreferences;

/** Power-up identifiers and helpers. */
final class PowerUps {

    public static final int UNDO = 0;
    public static final int SHUFFLE = 1;
    public static final int HINT = 2;
    public static final int BOMB = 3;
    public static final int COUNT = 4;
    public static final String[] NAMES = { "Undo", "Shuffle", "Hint", "Bomb" };

    private PowerUps() {
    }

    public static String key(int type) {
        switch (type) {
            case UNDO:
                return "pu_undo";
            case SHUFFLE:
                return "pu_shuffle";
            case HINT:
                return "pu_hint";
            default:
                return "pu_bomb";
        }
    }

    /** How many of each power-up a fresh install starts with. */
    public static int startingCount(int type) {
        return 2;
    }
}

/**
 * Central typed wrapper around [SharedPreferences]. Everything the game
 * persists goes through this class: settings, progress, stars, high score,
 * power-up counts, coins, the daily-reward marker and the Endless autosave.
 */
public class Prefs {

    private final SharedPreferences sp;

    public Prefs(Context context) {
        sp = context.getApplicationContext().getSharedPreferences("blockbrain_prefs", Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ settings
    public boolean getSoundOn() {
        return sp.getBoolean("sound_on", true);
    }

    public void setSoundOn(boolean v) {
        sp.edit().putBoolean("sound_on", v).apply();
    }

    public boolean getVibrateOn() {
        return sp.getBoolean("vibrate_on", true);
    }

    public void setVibrateOn(boolean v) {
        sp.edit().putBoolean("vibrate_on", v).apply();
    }

    // ---------------------------------------------------------------------- meta
    public int getHighScore() {
        return sp.getInt("high_score", 0);
    }

    public void setHighScore(int v) {
        sp.edit().putInt("high_score", v).apply();
    }

    public int getCoins() {
        return sp.getInt("coins", 0);
    }

    public void setCoins(int v) {
        sp.edit().putInt("coins", v).apply();
    }

    /** Highest unlocked puzzle level index (0-based). */
    public int getUnlockedLevel() {
        return sp.getInt("unlocked", 0);
    }

    public void setUnlockedLevel(int v) {
        sp.edit().putInt("unlocked", v).apply();
    }

    /** Next puzzle level the "Play" button continues from. */
    public int getCurrentLevel() {
        return sp.getInt("current", 0);
    }

    public void setCurrentLevel(int v) {
        sp.edit().putInt("current", v).apply();
    }

    // --------------------------------------------------------------------- stars
    public int getStars(int level) {
        return sp.getInt("stars_" + level, 0);
    }

    public void setStars(int level, int stars) {
        if (stars > getStars(level)) sp.edit().putInt("stars_" + level, stars).apply();
    }

    // ---------------------------------------------------------------- milestones
    /** One-time claim flag for the big reward of milestone level [index] (0-based). */
    public boolean getMilestoneClaimed(int index) {
        return sp.getBoolean("milestone_" + index, false);
    }

    public void setMilestoneClaimed(int index) {
        sp.edit().putBoolean("milestone_" + index, true).apply();
    }

    /** Special badge granted by completing level 1000. */
    public boolean getMasterBadge() {
        return sp.getBoolean("master_badge", false);
    }

    public void setMasterBadge(boolean v) {
        sp.edit().putBoolean("master_badge", v).apply();
    }

    // --------------------------------------------------------------- coins shop
    /** The 10-level band (current level / 10) in which Skip Level was last used. */
    public int getLastSkipBand() {
        return sp.getInt("last_skip_band", -1);
    }

    public void setLastSkipBand(int v) {
        sp.edit().putInt("last_skip_band", v).apply();
    }

    /** Skip Level is usable at most once per 10-level band. */
    public boolean canSkipLevel(int currentLevel) {
        return getLastSkipBand() != currentLevel / 10;
    }

    // ----------------------------------------------------------------- power-ups
    public int getPowerUp(int type) {
        return sp.getInt(PowerUps.key(type), PowerUps.startingCount(type));
    }

    public void setPowerUp(int type, int count) {
        sp.edit().putInt(PowerUps.key(type), Math.max(0, count)).apply();
    }

    public void addPowerUp(int type, int delta) {
        setPowerUp(type, getPowerUp(type) + delta);
    }

    // -------------------------------------------------------------- daily reward
    /** yyyyMMdd string of the last day the daily reward was claimed, or null. */
    public String getDailyLast() {
        return sp.getString("daily_last", null);
    }

    public void setDailyLast(String v) {
        sp.edit().putString("daily_last", v).apply();
    }

    // ------------------------------------------------------------------ tutorial
    /** True once the player skipped / finished the first-time tutorial. */
    public boolean getTutorialDone() {
        return sp.getBoolean("tutorial_done", false);
    }

    public void setTutorialDone(boolean v) {
        sp.edit().putBoolean("tutorial_done", v).apply();
    }

    // ----------------------------------------------------------- endless autosave
    public String getEndlessSave() {
        return sp.getString("endless_save", null);
    }

    public void setEndlessSave(String v) {
        sp.edit().putString("endless_save", v).apply();
    }

    // -------------------------------------------------------------------- resets
    /** Wipes all game progress (stars, unlocks, score, power-ups, coins).
     *  Sound / vibration settings are intentionally preserved. */
    public void resetProgress() {
        boolean sound = getSoundOn();
        boolean vibrate = getVibrateOn();
        sp.edit().clear().apply();
        setSoundOn(sound);
        setVibrateOn(vibrate);
    }
}

/**
 * Coins economy: shop prices rise slightly with the level tier
 * (tier = level / 50, 0..19). Skip Level has a deliberately high price and
 * is gated by [Prefs.canSkipLevel] (once per 10 levels).
 */
final class Shop {

    public static final int SKIP = 4; // pseudo power-up type used by the shop UI

    private static final int[] BASE = { 60, 60, 80, 100 }; // Undo, Shuffle, Hint, Bomb

    private Shop() {
    }

    /** Rounded coin price of a shop item at [tier]. */
    public static int price(int type, int tier) {
        if (type == SKIP) {
            int p = 1000 + tier * 250;
            return (p / 50) * 50;
        } else {
            float pf = BASE[Math.max(0, Math.min(3, type))] * (1f + tier * 0.22f);
            return Math.round(pf / 10f) * 10;
        }
    }
}
