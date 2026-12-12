package com.mobodevs.blockbrain;

/**
 * Cell value encoding. A cell is a single Int packed as
 * `(type shl 4) or colorIndex` so boards are cheap IntArrays.
 */
public final class Cell {

    public static final int TYPE_NONE = 0;
    public static final int TYPE_NORMAL = 1;   // colored block dropped by the player
    public static final int TYPE_STONE = 2;    // obstacle: only destroyed when an adjacent line clears
    public static final int TYPE_ICE = 3;      // block encased in ice: survives one line clear
    public static final int TYPE_TARGET = 4;   // gold target block: clearing its line counts for goals
    public static final int TYPE_LOCKED = 5;   // puzzle-only: pops when the player clears on a combo (x2+)

    public static final int EMPTY = 0;

    /** Color index reserved for target cells (see DrawKit palette). */
    public static final int TARGET_COLOR = 7;

    private Cell() {
    }

    public static int pack(int type, int color) {
        return (type << 4) | color;
    }

    public static int type(int v) {
        return v >> 4;
    }

    public static int color(int v) {
        return v & 0x0F;
    }

    public static int normal(int color) {
        return pack(TYPE_NORMAL, color);
    }

    public static int stone() {
        return pack(TYPE_STONE, 0);
    }

    public static int ice(int color) {
        return pack(TYPE_ICE, color);
    }

    public static int target() {
        return pack(TYPE_TARGET, TARGET_COLOR);
    }

    public static int locked() {
        return pack(TYPE_LOCKED, 0);
    }

    /** A stone or locked cell never completes a line (locked pops on combos). */
    public static boolean blocksLine(int v) {
        return v != EMPTY && type(v) != TYPE_STONE && type(v) != TYPE_LOCKED;
    }
}
