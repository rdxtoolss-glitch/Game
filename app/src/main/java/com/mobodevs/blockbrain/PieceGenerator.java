package com.mobodevs.blockbrain;

import java.util.Random;

public class PieceGenerator {

    public Piece randomPiece(Random rng, float difficulty) {
        float d = Math.max(0f, Math.min(1f, difficulty));
        float w1 = 6f;
        float w2 = 10f;
        float w3 = 16f;
        float w4 = 12f * (1f + d);
        float w5 = 4f * (1f + 2.5f * d);
        float total = w1 + w2 + w3 + w4 + w5;
        float roll = rng.nextFloat() * total;
        int size = 1;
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
                    if (roll < w4) size = 4; else size = 5;
                }
            }
        }
        java.util.List<ShapeDef> shapes = PieceShapes.bySize(size);
        ShapeDef shape = shapes.get(rng.nextInt(shapes.size()));
        return new Piece(shape.id, rng.nextInt(Cell.TARGET_COLOR));
    }

    public Piece[] generateTray(Board board, Random rng, float difficulty) {
        Piece[] tray = new Piece[3];
        for (int attempt = 0; attempt < 24; attempt++) {
            for (int i = 0; i < 3; i++) tray[i] = randomPiece(rng, difficulty);
            if (anyFits(board, tray)) return tray;
        }
        Piece forced = findAnyFittingShape(board, rng);
        tray[0] = forced;
        tray[1] = randomPiece(rng, difficulty);
        tray[2] = randomPiece(rng, difficulty);
        return tray;
    }

    public boolean rerollTray(Piece[] current, Board board, Random rng, float difficulty) {
        for (int attempt = 0; attempt < 24; attempt++) {
            for (int i = 0; i < current.length; i++) if (current[i] != null) current[i] = randomPiece(rng, difficulty);
            if (anyFits(board, current)) return true;
        }
        Piece forced = findAnyFittingShape(board, rng);
        if (forced != null) {
            for (int i = 0; i < current.length; i++) if (current[i] != null) current[i] = forced;
            return true;
        }
        return false;
    }

    private boolean anyFits(Board board, Piece[] tray) {
        for (Piece p : tray) if (p != null && fitsAnywhere(board, p)) return true;
        return false;
    }

    public boolean fitsAnywhere(Board board, Piece piece) {
        for (int r = 0; r + piece.shape.rows <= 8; r++) {
            for (int c = 0; c + piece.shape.cols <= 8; c++) {
                if (board.canPlace(piece, r, c)) return true;
            }
        }
        return false;
    }

    private Piece findAnyFittingShape(Board board, Random rng) {
        int[] order = { 0, 1, 2, 3, 4, 5, 6, 7, 8, 11, 9, 10, 12, 13, 14, 15,
                        16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29,
                        30, 31, 32, 33, 34, 35, 36, 37, 38 };
        for (int id : order) {
            Piece piece = new Piece(id, rng.nextInt(Cell.TARGET_COLOR));
            if (fitsAnywhere(board, piece)) return piece;
        }
        return null;
    }
}
