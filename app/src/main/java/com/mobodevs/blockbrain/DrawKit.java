package com.mobodevs.blockbrain;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

public class DrawKit {

    public static final int[] PALETTE = {
        0xFF3D8BFF, 0xFFFF8A1C, 0xFFFFD23F, 0xFFB36BFF,
        0xFF25D0B0, 0xFFFF4D6D, 0xFF57D95A, 0xFFFFC53D,
    };
    public static final int STONE = 0xFF8A93A8;
    public static final int STONE_DARK = 0xFF596175;
    public static final int ICE_TINT = 0xAA9FD8FF;
    public static final int VALID_GHOST = 0xFF35D98E;
    public static final int INVALID_GHOST = 0xFFFF4D5A;

    public static final int STYLE_PRIMARY = 0;
    public static final int STYLE_SECOND = 1;
    public static final int STYLE_GOLD = 2;
    public static final int STYLE_DANGER = 3;

    public final Paint bgPaint = new Paint();
    public final Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public final Paint particlePaint = new Paint();
    public final Paint floatTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint textSmall = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textMed = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textBig = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textHuge = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Typeface fontRegular = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL);
    private final Typeface fontBold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
    private final Typeface fontBlack = Typeface.create("sans-serif-black", Typeface.NORMAL);
    private final Matrix shaderMatrix = new Matrix();

    private LinearGradient[] cellGradients = new LinearGradient[PALETTE.length];
    private LinearGradient stoneGradient;
    private float gradientsForSize = -1f;
    private LinearGradient buttonGradient;
    private float buttonGradientForW = -1f;

    private final java.util.HashMap<Integer, Path> starPaths = new java.util.HashMap<>();

    private final Path unitPlay = new Path();
    private final Path unitUndoTip = new Path();
    private final Path unitArrowHead = new Path();
    private final Path unitTrophy = new Path();
    private final RectF scratchRect = new RectF();

    public long animMs = 0L;
    public long rippleStartMs = 0L;

    private final Layout layout;

    public DrawKit(Layout layout) {
        this.layout = layout;
        panelPaint.setStyle(Paint.Style.FILL);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        textSmall.setTypeface(fontBold);
        textSmall.setColor(Color.WHITE);
        textMed.setTypeface(fontBold);
        textMed.setColor(Color.WHITE);
        textBig.setTypeface(fontBold);
        textBig.setColor(Color.WHITE);
        textHuge.setTypeface(fontBlack);
        textHuge.setColor(Color.WHITE);
        floatTextPaint.setTypeface(fontBold);
        floatTextPaint.setTextAlign(Paint.Align.CENTER);

        unitPlay.moveTo(-0.5f, -0.6f);
        unitPlay.lineTo(0.55f, 0f);
        unitPlay.lineTo(-0.5f, 0.6f);
        unitPlay.close();

        unitUndoTip.moveTo(0f, 0f);
        unitUndoTip.lineTo(0.9f, -0.55f);
        unitUndoTip.lineTo(0.9f, 0.55f);
        unitUndoTip.close();

        unitArrowHead.moveTo(0f, 0f);
        unitArrowHead.lineTo(-0.8f, -0.5f);
        unitArrowHead.lineTo(-0.8f, 0.5f);
        unitArrowHead.close();
    }

    public void ensureGradients(float cellSize, float buttonW) {
        if (gradientsForSize != cellSize) {
            gradientsForSize = cellSize;
            for (int i = 0; i < PALETTE.length; i++) {
                cellGradients[i] = new LinearGradient(
                    0f, 0f, 0f, cellSize,
                    lighten(PALETTE[i], 0.35f), PALETTE[i], Shader.TileMode.CLAMP
                );
            }
            stoneGradient = new LinearGradient(
                0f, 0f, 0f, cellSize,
                lighten(STONE, 0.30f), STONE_DARK, Shader.TileMode.CLAMP
            );
        }
        if (buttonGradientForW != buttonW) {
            buttonGradientForW = buttonW;
            buttonGradient = new LinearGradient(
                0f, 0f, buttonW, buttonW,
                0xFF4A6CF7, 0xFF7B4DF7, Shader.TileMode.CLAMP
            );
        }
    }

    private int lighten(int color, float amount) {
        int r = Math.round(Color.red(color) + (255 - Color.red(color)) * amount);
        int g = Math.round(Color.green(color) + (255 - Color.green(color)) * amount);
        int b = Math.round(Color.blue(color) + (255 - Color.blue(color)) * amount);
        return Color.rgb(Math.min(255, r), Math.min(255, g), Math.min(255, b));
    }

    /** Anchors a shared vertical gradient to one cell's rectangle. */
    private void anchorGradient(LinearGradient gradient, float x, float y, float s) {
        if (gradient == null) return;
        float k = gradientsForSize / Math.max(1f, s);
        shaderMatrix.setScale(k, k);
        shaderMatrix.postTranslate(-x * k, -y * k);
        gradient.setLocalMatrix(shaderMatrix);
    }

    public void text(Canvas c, String s, float x, float y, float sizePx, int color, boolean bold) {
        textPaint.setTextSize(sizePx);
        textPaint.setTypeface(bold ? fontBold : fontRegular);
        textPaint.setColor(color);
        c.drawText(s, x, y, textPaint);
    }

    public void textCentered(Canvas c, String s, float x, float y, float sizePx, int color, boolean black) {
        textPaint.setTextSize(sizePx);
        textPaint.setTypeface(black ? fontBlack : fontBold);
        textPaint.setColor(color);
        textPaint.setTextAlign(Paint.Align.CENTER);
        c.drawText(s, x, y, textPaint);
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    public Paint smallText() {
        textSmall.setTextSize(12 * layout.dp);
        return textSmall;
    }

    public Paint medText() {
        textMed.setTextSize(15 * layout.dp);
        return textMed;
    }

    public Paint bigText() {
        textBig.setTextSize(22 * layout.dp);
        return textBig;
    }

    public Paint hugeText() {
        textHuge.setTextSize(34 * layout.dp);
        return textHuge;
    }

    public void panel(Canvas c, RectF rect, float radius, int color) {
        panelPaint.setColor(color);
        c.drawRoundRect(rect, radius, radius, panelPaint);
    }

    public void panelStroke(Canvas c, RectF rect, float radius, int color, float width) {
        panelStroke(c, rect, radius, color, width, 255);
    }

    public void panelStroke(Canvas c, RectF rect, float radius, int color, float width, int alpha) {
        strokePaint.setColor(color);
        strokePaint.setAlpha(alpha);
        strokePaint.setStrokeWidth(width);
        c.drawRoundRect(rect, radius, radius, strokePaint);
        strokePaint.setAlpha(255);
    }

    public void button(Canvas c, RectF rect, String label, int style, boolean pressed, boolean enabled, int rippleId) {
        c.save();
        if (pressed) { c.translate(rect.centerX(), rect.centerY()); c.scale(0.95f, 0.95f); }
        if (style == STYLE_PRIMARY) {
            fillPaint.setShader(buttonGradient);
        } else if (style == STYLE_SECOND) {
            fillPaint.setShader(null);
            fillPaint.setColor(pressed ? 0xFF2C3560 : 0xFF232B4E);
        } else if (style == STYLE_GOLD) {
            fillPaint.setShader(null);
            fillPaint.setColor(pressed ? 0xFFB8860B : 0xFFFFC53D);
        } else {
            fillPaint.setShader(null);
            fillPaint.setColor(pressed ? 0xFF7A2334 : 0xFFB02E44);
        }
        fillPaint.setAlpha(enabled ? 255 : 110);
        float r = rect.height() / 2.2f;
        c.drawRoundRect(rect, r, r, fillPaint);
        fillPaint.setShader(null);
        fillPaint.setAlpha(255);

        if (style == STYLE_SECOND) {
            strokePaint.setColor(pressed ? 0xFF6A78B4 : 0xFF4A5690);
            strokePaint.setStrokeWidth(1.5f * layout.dp);
            c.drawRoundRect(rect, r, r, strokePaint);
        }

        int textColor;
        if (style == STYLE_GOLD) textColor = 0xFF3A2A00;
        else if (style == STYLE_SECOND) textColor = 0xFFB9C3E8;
        else textColor = Color.WHITE;

        if (pressed && rippleId >= 0) {
            long rt = animMs - rippleStartMs;
            rt = Math.max(0, Math.min(220L, rt));
            float t = (float) rt / 220f;
            float alpha = (1f - t) * 120f;
            strokePaint.setColor(0xFFFFC53D);
            strokePaint.setAlpha((int) Math.min(255, Math.max(0, alpha)));
            strokePaint.setStrokeWidth(2f * layout.dp);
            c.drawCircle(rect.centerX(), rect.centerY(), rect.width() * (0.35f + 0.65f * t), strokePaint);
            strokePaint.setAlpha(255);
        }
        float size = rect.height() * 0.36f;
        textPaint.setTextSize(size);
        float baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f;
        textCentered(c, label, rect.centerX(), baseline, size, textColor, false);
        c.restore();
    }

    public void toggle(Canvas c, RectF rect, String label, boolean on, boolean pressed) {
        float switchW = rect.height() * 0.9f;
        float sx = rect.right - switchW;
        panel(c, rect, rect.height() / 2f, pressed ? 0xFF242C4C : 0xFF1B2240);
        textPaint.setTextSize(rect.height() * 0.4f);
        textPaint.setColor(0xFFDDE4FF);
        c.drawText(label, rect.left + 18 * layout.dp, rect.centerY() + textPaint.getTextSize() * 0.35f, textPaint);

        RectF track = scratchRect;
        track.set(sx, rect.centerY() - switchW * 0.32f, rect.right, rect.centerY() + switchW * 0.32f);
        fillPaint.setShader(null);
        fillPaint.setColor(on ? 0xFF35D98E : 0xFF3A4368);
        float tr = track.height() / 2f;
        c.drawRoundRect(track, tr, tr, fillPaint);
        float knobR = track.height() * 0.42f;
        float kx = on ? (track.right - track.height() / 2f) : (track.left + track.height() / 2f);
        fillPaint.setColor(Color.WHITE);
        c.drawCircle(kx, track.centerY(), knobR, fillPaint);
    }

    public void cell(Canvas c, float x, float y, float s, int colorIndex, int alpha) {
        anchorGradient(cellGradients[colorIndex], x, y, s);
        fillPaint.setShader(cellGradients[colorIndex]);
        fillPaint.setAlpha(alpha);
        float r = s * 0.24f;
        c.drawRoundRect(x, y, x + s, y + s, r, r, fillPaint);
        fillPaint.setShader(null);
        fillPaint.setColor(Color.WHITE);
        fillPaint.setAlpha((int) (alpha * 0.22f));
        c.drawRoundRect(x + s * 0.12f, y + s * 0.10f, x + s * 0.88f, y + s * 0.30f, s * 0.1f, s * 0.1f, fillPaint);
        fillPaint.setAlpha(255);
    }

    public void stoneCell(Canvas c, float x, float y, float s, int cellIndex) {
        anchorGradient(stoneGradient, x, y, s);
        fillPaint.setShader(stoneGradient);
        float r = s * 0.24f;
        c.drawRoundRect(x, y, x + s, y + s, r, r, fillPaint);
        fillPaint.setShader(null);
        strokePaint.setColor(0xFF3A4152);
        strokePaint.setStrokeWidth(s * 0.06f);
        long h = (cellIndex * 2654435761L) & 0xFFFFFFFFL;
        for (int k = 0; k < 3; k++) {
            h = (h * 48271 + 11) & 0xFFFFFFFFL;
            float f1 = ((int) ((h >>> 8) & 0xFF)) / 255f;
            h = (h * 48271 + 11) & 0xFFFFFFFFL;
            float f2 = ((int) ((h >>> 8) & 0xFF)) / 255f;
            h = (h * 48271 + 11) & 0xFFFFFFFFL;
            float f3 = ((int) ((h >>> 8) & 0xFF)) / 255f;
            float cx = x + s * (0.2f + 0.6f * f1);
            float cy = y + s * (0.2f + 0.6f * f2);
            c.drawLine(cx, cy, cx + (f3 - 0.5f) * s * 0.7f, cy + (f2 - 0.5f) * s * 0.7f, strokePaint);
        }
        strokePaint.setColor(Color.WHITE);
        strokePaint.setAlpha(40);
        strokePaint.setStrokeWidth(s * 0.05f);
        c.drawRoundRect(x, y, x + s, y + s, r, r, strokePaint);
        strokePaint.setAlpha(255);
    }

    public void iceCell(Canvas c, float x, float y, float s, int colorIndex) {
        cell(c, x, y, s, colorIndex);
        fillPaint.setShader(null);
        fillPaint.setColor(ICE_TINT);
        float r = s * 0.24f;
        c.drawRoundRect(x + s * 0.06f, y + s * 0.06f, x + s * 0.94f, y + s * 0.94f, r, r, fillPaint);
        strokePaint.setColor(Color.WHITE);
        strokePaint.setAlpha(140);
        strokePaint.setStrokeWidth(s * 0.06f);
        c.drawRoundRect(x + s * 0.10f, y + s * 0.10f, x + s * 0.90f, y + s * 0.90f, r * 0.8f, r * 0.8f, strokePaint);
        strokePaint.setStrokeWidth(s * 0.08f);
        c.drawLine(x + s * 0.28f, y + s * 0.72f, x + s * 0.60f, y + s * 0.28f, strokePaint);
        strokePaint.setAlpha(255);
    }

    public void targetCell(Canvas c, float x, float y, float s, float pulse) {
        cell(c, x, y, s, 7);
        strokePaint.setColor(0xFF8A6200);
        strokePaint.setStrokeWidth(s * 0.08f);
        c.drawCircle(x + s / 2f, y + s / 2f, s * 0.28f, strokePaint);
        strokePaint.setColor(Color.WHITE);
        strokePaint.setAlpha((int) Math.min(255, Math.max(0, (110 + 80 * pulse))));
        c.drawCircle(x + s / 2f, y + s / 2f, s * (0.34f + 0.03f * pulse), strokePaint);
        strokePaint.setAlpha(255);
    }

    public void emptyCell(Canvas c, float x, float y, float s) {
        fillPaint.setShader(null);
        fillPaint.setColor(0xFF171E38);
        float r = s * 0.24f;
        c.drawRoundRect(x, y, x + s, y + s, r, r, fillPaint);
    }

    public void star(Canvas c, float cx, float cy, float size, boolean filled, int alpha) {
        int key = (int) (size * 4);
        Path path = starPaths.get(key);
        if (path == null) {
            path = new Path();
            float outer = size / 2f;
            float inner = outer * 0.45f;
            for (int i = 0; i < 10; i++) {
                float radius = (i % 2 == 0) ? outer : inner;
                float angle = -1.5708f + i * 0.62832f;
                float px = (float) Math.cos(angle) * radius;
                float py = (float) Math.sin(angle) * radius;
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            path.close();
            starPaths.put(key, path);
        }
        fillPaint.setShader(null);
        fillPaint.setColor(filled ? 0xFFFFC53D : 0xFF333C5E);
        fillPaint.setAlpha(alpha);
        c.save();
        c.translate(cx, cy);
        c.drawPath(path, fillPaint);
        c.restore();
        fillPaint.setAlpha(255);
    }

    public void powerIcon(Canvas c, int type, float cx, float cy, float r, int color) {
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(r * 0.18f);
        fillPaint.setShader(null);
        if (type == PowerUps.UNDO) {
            strokePaint.setStyle(Paint.Style.STROKE);
            c.drawArc(cx - r * 0.6f, cy - r * 0.6f, cx + r * 0.6f, cy + r * 0.6f, 90f, 250f, false, strokePaint);
            strokePaint.setStyle(Paint.Style.FILL);
            drawUnitPath(c, unitUndoTip, cx - r * 0.55f, cy - r * 0.85f, r, fillPaint);
        } else if (type == PowerUps.SHUFFLE) {
            strokePaint.setStyle(Paint.Style.STROKE);
            c.drawLine(cx - r * 0.7f, cy - r * 0.35f, cx + r * 0.7f, cy + r * 0.35f, strokePaint);
            c.drawLine(cx - r * 0.7f, cy + r * 0.35f, cx + r * 0.7f, cy - r * 0.35f, strokePaint);
            arrowHead(c, cx + r * 0.7f, cy + r * 0.35f, r);
            arrowHead(c, cx + r * 0.7f, cy - r * 0.35f, r);
        } else if (type == PowerUps.HINT) {
            fillPaint.setColor(color);
            strokePaint.setStyle(Paint.Style.STROKE);
            c.drawCircle(cx, cy - r * 0.15f, r * 0.45f, strokePaint);
            fillPaint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy - r * 0.15f, r * 0.18f, fillPaint);
            c.drawLine(cx - r * 0.2f, cy + r * 0.42f, cx + r * 0.2f, cy + r * 0.42f, strokePaint);
            c.drawLine(cx - r * 0.16f, cy + r * 0.62f, cx + r * 0.16f, cy + r * 0.62f, strokePaint);
        } else if (type == PowerUps.BOMB) {
            fillPaint.setColor(color);
            fillPaint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx - r * 0.1f, cy + r * 0.15f, r * 0.5f, fillPaint);
            strokePaint.setStyle(Paint.Style.STROKE);
            c.drawLine(cx + r * 0.15f, cy - r * 0.2f, cx + r * 0.5f, cy - r * 0.6f, strokePaint);
            fillPaint.setColor(0xFFFFD23F);
            c.drawCircle(cx + r * 0.55f, cy - r * 0.68f, r * 0.16f, fillPaint);
        }
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    private void arrowHead(Canvas c, float x, float y, float r) {
        fillPaint.setColor(strokePaint.getColor());
        fillPaint.setStyle(Paint.Style.FILL);
        drawUnitPath(c, unitArrowHead, x, y, r, fillPaint);
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    public void coinIcon(Canvas c, float cx, float cy, float r, int color) {
        fillPaint.setShader(null);
        fillPaint.setColor(color);
        fillPaint.setAlpha(255);
        c.drawCircle(cx, cy, r, fillPaint);
        strokePaint.setColor(0xFF8A6200);
        strokePaint.setStrokeWidth(Math.max(1f, r * 0.12f));
        c.drawCircle(cx, cy, r, strokePaint);
        strokePaint.setAlpha(255);
    }

    public void trophyIcon(Canvas c, float cx, float cy, float r, int color) {
        float w = r * 1.6f;
        float top = cy - r * 0.85f;
        float base = cy + r * 0.75f;
        Path p = unitTrophy;
        p.reset();
        p.moveTo(cx - w, top);
        p.lineTo(cx - w, base);
        p.quadTo(cx - w, base + r * 0.30f, cx - w + w * 0.5f, base + r * 0.36f);
        p.lineTo(cx + w - w * 0.5f, base + r * 0.36f);
        p.quadTo(cx + w, base + r * 0.30f, cx + w, base);
        p.lineTo(cx + w, top);
        p.quadTo(cx + w, top - r * 0.30f, cx, top - r * 0.35f);
        p.quadTo(cx - w, top - r * 0.30f, cx - w, top);
        p.close();
        fillPaint.setShader(null);
        fillPaint.setColor(color);
        fillPaint.setAlpha(255);
        c.drawPath(p, fillPaint);
        fillPaint.setShader(null);
        fillPaint.setAlpha(255);
    }

    public void pauseIcon(Canvas c, float cx, float cy, float r, int color) {
        fillPaint.setShader(null);
        fillPaint.setColor(color);
        c.drawRoundRect(cx - r * 0.42f, cy - r * 0.55f, cx - r * 0.12f, cy + r * 0.55f, r * 0.1f, r * 0.1f, fillPaint);
        c.drawRoundRect(cx + r * 0.12f, cy - r * 0.55f, cx + r * 0.42f, cy + r * 0.55f, r * 0.1f, r * 0.1f, fillPaint);
    }

    public void playIcon(Canvas c, float cx, float cy, float r, int color) {
        fillPaint.setShader(null);
        fillPaint.setColor(color);
        drawUnitPath(c, unitPlay, cx, cy, r, fillPaint);
    }

    public void lockIcon(Canvas c, float cx, float cy, float s, int color) {
        fillPaint.setShader(null);
        fillPaint.setColor(color);
        c.drawRoundRect(cx - s * 0.4f, cy - s * 0.1f, cx + s * 0.4f, cy + s * 0.45f, s * 0.12f, s * 0.12f, fillPaint);
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(s * 0.12f);
        strokePaint.setStyle(Paint.Style.STROKE);
        c.drawArc(cx - s * 0.25f, cy - s * 0.55f, cx + s * 0.25f, cy + s * 0.05f, 180f, 180f, false, strokePaint);
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    private LinearGradient bgGradient;
    private float bgForH = -1f;

    public void drawBackground(Canvas c) {
        float h = layout.screenH;
        if (bgForH != h) {
            bgForH = h;
            bgGradient = new LinearGradient(0f, 0f, 0f, h, 0xFF0A0D1A, 0xFF161D3A, Shader.TileMode.CLAMP);
        }
        bgPaint.setShader(bgGradient);
        c.drawRoundRect(0f, 0f, layout.screenW, h, 0f, 0f, bgPaint);
        bgPaint.setShader(null);
    }

    private void drawUnitPath(Canvas c, Path path, float cx, float cy, float r, Paint paint) {
        c.save();
        c.translate(cx, cy);
        c.scale(r, r);
        c.drawPath(path, paint);
        c.restore();
    }
    public void cell(Canvas c, float x, float y, float s, int colorIndex) {
        cell(c, x, y, s, colorIndex, 255);
    }
}
