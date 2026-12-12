package com.mobodevs.blockbrain;

import android.graphics.RectF;

public class Layout {

    public float screenW = 0f;
    public float screenH = 0f;
    public float dp = 1f;

    public final RectF hudTop = new RectF();
    public final RectF board = new RectF();
    public final RectF powerRow = new RectF();
    public final RectF tray = new RectF();
    public final RectF[] slots = { new RectF(), new RectF(), new RectF() };
    public final RectF powerBtn = new RectF();
    public final RectF pauseBtn = new RectF();
    public float cell = 0f;
    public float cellInner = 0f;

    public final RectF homeTitle = new RectF();
    public final RectF homeButtons = new RectF();
    public final RectF homeSub = new RectF();

    public final RectF levelGrid = new RectF();
    public float levelBtnSize = 0f;
    public float levelGap = 0f;
    public int levelCols = 10;

    public final RectF settingsRows = new RectF();

    public final RectF dialogPanel = new RectF();
    public final RectF toast = new RectF();

    public void computeLayout(int w, int h, float density) {
        screenW = w;
        screenH = h;
        dp = density;
        float d = dp;

        float pad = 12 * d;
        float topPad = 6 * d;
        float bottomPad = 10 * d;
        float gap = 8 * d;

        float contentH = screenH - topPad - bottomPad - 3 * gap;
        contentH = Math.max(0f, contentH);
        float hudH = 56 * d;
        float powerH = 52 * d;
        float trayH = 118 * d;
        float minBoard = 40 * d;
        float zones = hudH + powerH + trayH;
        if (zones + minBoard > contentH) {
            float f = (contentH - minBoard) / zones;
            f = Math.max(0.55f, Math.min(1f, f));
            hudH = hudH * f;
            hudH = Math.max(36 * d, hudH);
            powerH = powerH * f;
            powerH = Math.max(38 * d, powerH);
            trayH = trayH * f;
            trayH = Math.max(56 * d, trayH);
            zones = hudH + powerH + trayH;
        }

        float availableForBoard = contentH - zones;
        availableForBoard = Math.max(0f, availableForBoard);
        float boardSize = Math.min(availableForBoard, screenW - 2 * pad);

        hudTop.set(pad, topPad, screenW - pad, topPad + hudH);
        float slack = availableForBoard - boardSize;
        slack = Math.max(0f, slack);
        float boardTop = hudTop.bottom + gap + slack / 2f;
        board.set((screenW - boardSize) / 2f, boardTop, (screenW + boardSize) / 2f, boardTop + boardSize);
        powerRow.set(pad, board.bottom + gap, screenW - pad, board.bottom + gap + powerH);
        tray.set(pad, powerRow.bottom + gap, screenW - pad, powerRow.bottom + gap + trayH);

        cell = boardSize / 8f;
        cellInner = cell - Math.min(2 * d, cell * 0.14f);

        float slotW = tray.width() / 3f;
        for (int i = 0; i < 3; i++) {
            slots[i].set(pad + i * slotW, tray.top, pad + (i + 1) * slotW, tray.bottom);
        }

        float btnSize = Math.max(48 * d, Math.min(52 * d, powerH * 0.92f));
        powerBtn.set(0f, 0f, btnSize, btnSize);

        float pr = Math.min(hudH * 0.4f, 20 * d);
        pauseBtn.set(screenW - pad - pr * 2, hudTop.centerY() - pr, screenW - pad, hudTop.centerY() + pr);

        homeTitle.set(0f, screenH * 0.14f, screenW, screenH * 0.14f + 64 * d);
        homeButtons.set(24 * d, screenH * 0.30f, screenW - 24 * d, screenH * 0.30f);
        homeSub.set(pad, screenH - 40 * d, screenW - pad, screenH - 8 * d);

        levelGrid.set(pad, 64 * d, screenW - pad, screenH - 16 * d);
        levelGap = 5 * d;
        levelBtnSize = (levelGrid.width() - (levelCols - 1) * levelGap) / levelCols;
        levelBtnSize = Math.min(44 * d, levelBtnSize);

        settingsRows.set(pad, 72 * d, screenW - pad, screenH - 24 * d);

        float dw = Math.min(screenW - 48 * d, 340 * d);
        dialogPanel.set((screenW - dw) / 2f, 0f, (screenW + dw) / 2f, 0f);
        toast.set(screenW * 0.1f, screenH - 66 * d, screenW * 0.9f, screenH - 26 * d);
    }

    public void powerRect(int type, RectF out) {
        float size = powerBtn.width();
        float spacing = screenW / 5f;
        float cx = screenW / 2f + (type - 1.5f) * spacing;
        float cy = powerRow.centerY();
        out.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
    }

    public void levelRect(int index, float scroll, RectF out) {
        int col = index % levelCols;
        int row = index / levelCols;
        float left = levelGrid.left + col * (levelBtnSize + levelGap);
        float top = levelGrid.top + 8 * dp + row * (levelBtnSize + levelGap) - scroll;
        out.set(left, top, left + levelBtnSize, top + levelBtnSize);
    }

    public float levelContentHeight(int levelCount) {
        int rows = (levelCount + levelCols - 1) / levelCols;
        return rows * (levelBtnSize + levelGap) + 16 * dp;
    }
}
