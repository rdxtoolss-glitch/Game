package com.mobodevs.blockbrain;

/**
 * A static polyomino shape defined with string art ('X' = filled cell).
 * IDs are stable because they are persisted in the Endless autosave.
 */
final class ShapeDef {

    public final int id;
    public final int rows;
    public final int cols;
    public final int[] cells;
    public final int size;

    public ShapeDef(int id, String[] pattern) {
        this.id = id;
        this.rows = pattern.length;
        int maxLen = 0;
        for (String row : pattern) maxLen = Math.max(maxLen, row.length());
        this.cols = maxLen;
        int n = 0;
        for (String row : pattern) {
            for (int c = 0; c < row.length(); c++) if (row.charAt(c) == 'X') n++;
        }
        this.size = n;
        int[] cs = new int[n * 2];
        int i = 0;
        for (int r = 0; r < pattern.length; r++) {
            for (int c = 0; c < pattern[r].length(); c++) {
                if (pattern[r].charAt(c) == 'X') { cs[i++] = r; cs[i++] = c; }
            }
        }
        this.cells = cs;
    }
}

/**
 * Full shape catalogue — 1..5 cell pieces, no rotation in game (so both
 * orientations of asymmetric shapes are provided as separate shapes).
 */
final class PieceShapes {

    public static final java.util.List<ShapeDef> ALL = new java.util.ArrayList<>();

    private static final java.util.HashMap<Integer, ShapeDef> BY_ID = new java.util.HashMap<>();

    static {
        int id = 0;
        ShapeDef s0 = new ShapeDef(0, new String[] { "X" });
        ALL.add(s0);
        BY_ID.put(0, s0);
        ShapeDef s1 = new ShapeDef(1, new String[] { "XX" });
        ALL.add(s1);
        BY_ID.put(1, s1);
        ShapeDef s2 = new ShapeDef(2, new String[] { "X", "X" });
        ALL.add(s2);
        BY_ID.put(2, s2);
        ShapeDef s3 = new ShapeDef(3, new String[] { "XXX" });
        ALL.add(s3);
        BY_ID.put(3, s3);
        ShapeDef s4 = new ShapeDef(4, new String[] { "X", "X", "X" });
        ALL.add(s4);
        BY_ID.put(4, s4);
        ShapeDef s5 = new ShapeDef(5, new String[] { "XX", "X." });
        ALL.add(s5);
        BY_ID.put(5, s5);
        ShapeDef s6 = new ShapeDef(6, new String[] { "XX", ".X" });
        ALL.add(s6);
        BY_ID.put(6, s6);
        ShapeDef s7 = new ShapeDef(7, new String[] { "X.", "XX" });
        ALL.add(s7);
        BY_ID.put(7, s7);
        ShapeDef s8 = new ShapeDef(8, new String[] { ".X", "XX" });
        ALL.add(s8);
        BY_ID.put(8, s8);
        ShapeDef s9 = new ShapeDef(9, new String[] { "XXXX" });
        ALL.add(s9);
        BY_ID.put(9, s9);
        ShapeDef s10 = new ShapeDef(10, new String[] { "X", "X", "X", "X" });
        ALL.add(s10);
        BY_ID.put(10, s10);
        ShapeDef s11 = new ShapeDef(11, new String[] { "XX", "XX" });
        ALL.add(s11);
        BY_ID.put(11, s11);
        ShapeDef s12 = new ShapeDef(12, new String[] { "XXX", ".X." });
        ALL.add(s12);
        BY_ID.put(12, s12);
        ShapeDef s13 = new ShapeDef(13, new String[] { ".X.", "XXX" });
        ALL.add(s13);
        BY_ID.put(13, s13);
        ShapeDef s14 = new ShapeDef(14, new String[] { "X.", "XX", "X." });
        ALL.add(s14);
        BY_ID.put(14, s14);
        ShapeDef s15 = new ShapeDef(15, new String[] { ".X", "XX", ".X" });
        ALL.add(s15);
        BY_ID.put(15, s15);
        ShapeDef s16 = new ShapeDef(16, new String[] { "X.", "X.", "XX" });
        ALL.add(s16);
        BY_ID.put(16, s16);
        ShapeDef s17 = new ShapeDef(17, new String[] { ".X", ".X", "XX" });
        ALL.add(s17);
        BY_ID.put(17, s17);
        ShapeDef s18 = new ShapeDef(18, new String[] { "XX", "X.", "X." });
        ALL.add(s18);
        BY_ID.put(18, s18);
        ShapeDef s19 = new ShapeDef(19, new String[] { "XX", ".X", ".X" });
        ALL.add(s19);
        BY_ID.put(19, s19);
        ShapeDef s20 = new ShapeDef(20, new String[] { ".XX", "XX." });
        ALL.add(s20);
        BY_ID.put(20, s20);
        ShapeDef s21 = new ShapeDef(21, new String[] { "XX.", ".XX" });
        ALL.add(s21);
        BY_ID.put(21, s21);
        ShapeDef s22 = new ShapeDef(22, new String[] { "X.", "XX", ".X" });
        ALL.add(s22);
        BY_ID.put(22, s22);
        ShapeDef s23 = new ShapeDef(23, new String[] { ".X", "XX", "X." });
        ALL.add(s23);
        BY_ID.put(23, s23);
        ShapeDef s24 = new ShapeDef(24, new String[] { "XXXXX" });
        ALL.add(s24);
        BY_ID.put(24, s24);
        ShapeDef s25 = new ShapeDef(25, new String[] { "X", "X", "X", "X", "X" });
        ALL.add(s25);
        BY_ID.put(25, s25);
        ShapeDef s26 = new ShapeDef(26, new String[] { "X.", "X.", "X.", "XX" });
        ALL.add(s26);
        BY_ID.put(26, s26);
        ShapeDef s27 = new ShapeDef(27, new String[] { ".X", ".X", ".X", "XX" });
        ALL.add(s27);
        BY_ID.put(27, s27);
        ShapeDef s28 = new ShapeDef(28, new String[] { "XX", "X.", "X.", "X." });
        ALL.add(s28);
        BY_ID.put(28, s28);
        ShapeDef s29 = new ShapeDef(29, new String[] { "XX", ".X", ".X", ".X" });
        ALL.add(s29);
        BY_ID.put(29, s29);
        ShapeDef s30 = new ShapeDef(30, new String[] { "XXX", ".X.", ".X." });
        ALL.add(s30);
        BY_ID.put(30, s30);
        ShapeDef s31 = new ShapeDef(31, new String[] { "X.", "XXX", "X." });
        ALL.add(s31);
        BY_ID.put(31, s31);
        ShapeDef s32 = new ShapeDef(32, new String[] { "XX", "XX", "X." });
        ALL.add(s32);
        BY_ID.put(32, s32);
        ShapeDef s33 = new ShapeDef(33, new String[] { "XX", "XX", ".X" });
        ALL.add(s33);
        BY_ID.put(33, s33);
        ShapeDef s34 = new ShapeDef(34, new String[] { "X.X", "XXX" });
        ALL.add(s34);
        BY_ID.put(34, s34);
        ShapeDef s35 = new ShapeDef(35, new String[] { "XXX", "X.X" });
        ALL.add(s35);
        BY_ID.put(35, s35);
        ShapeDef s36 = new ShapeDef(36, new String[] { "X..", "XX.", ".XX" });
        ALL.add(s36);
        BY_ID.put(36, s36);
        ShapeDef s37 = new ShapeDef(37, new String[] { "XX.", ".XX", "..X" });
        ALL.add(s37);
        BY_ID.put(37, s37);
        ShapeDef s38 = new ShapeDef(38, new String[] { ".X.", "XXX", ".X." });
        ALL.add(s38);
        BY_ID.put(38, s38);
    }

    public static ShapeDef byId(int id) {
        ShapeDef d = BY_ID.get(id);
        return d != null ? d : ALL.get(0);
    }

    /** Piece sizes 1..5, used by the generator's difficulty weighting. */
    public static java.util.List<ShapeDef> bySize(int size) {
        java.util.List<ShapeDef> res = new java.util.ArrayList<>();
        for (ShapeDef s : ALL) if (s.size == size) res.add(s);
        return res;
    }
}

/** One draggable piece: a shape plus its color. */
public final class Piece {

    public final int shapeId;
    public final int colorIndex;
    public final ShapeDef shape;

    public Piece(int shapeId, int colorIndex) {
        this.shapeId = shapeId;
        this.colorIndex = colorIndex;
        this.shape = PieceShapes.byId(shapeId);
    }

    public boolean canPlace(Board board, int r, int c) {
        return board.canPlace(this, r, c);
    }
}
