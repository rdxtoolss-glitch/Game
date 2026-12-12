package com.mobodevs.blockbrain;

import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * Effect systems. Every pool is pre-allocated once, so running them never
 * allocates inside the frame loop.
 */

/** Simple colored square particles with gravity and fade-out. */
class ParticleSystem {

    public static class Particle {
        public boolean active;
        public float x;
        public float y;
        public float vx;
        public float vy;
        public float life;
        public float maxLife = 1f;
        public float size = 6f;
        public int color;
    }

    private final Particle[] pool = new Particle[320];
    private int next;

    public ParticleSystem() {
        for (int i = 0; i < pool.length; i++) pool[i] = new Particle();
    }

    /** Read-only access for the renderer; iterate + check [Particle.active]. */
    public Particle[] getAll() {
        return pool;
    }

    public void update(float dt) {
        for (Particle p : pool) {
            if (!p.active) continue;
            p.life -= dt;
            if (p.life <= 0f) { p.active = false; continue; }
            p.vy += 1100f * dt; // gravity
            p.x += p.vx * dt;
            p.y += p.vy * dt;
        }
    }

    public int count() {
        int n = 0;
        for (Particle p : pool) if (p.active) n++;
        return n;
    }

    /** Deactivates every particle (used when a game restarts). */
    public void clear() {
        for (Particle p : pool) p.active = false;
    }

    public void burst(float cx, float cy, int color, int count, float spread, float upBias) {
        int n = Math.min(count, pool.length);
        for (int i = 0; i < n; i++) {
            Particle p = pool[next];
            next = (next + 1) % pool.length;
            float angle = ((float) i / n + (float) Math.random() * 0.35f) * 6.2832f;
            float speed = spread * (0.35f + (float) Math.random() * 0.65f);
            p.active = true;
            p.x = cx + ((float) Math.random() - 0.5f) * 10f;
            p.y = cy + ((float) Math.random() - 0.5f) * 10f;
            p.vx = (float) Math.cos(angle) * speed;
            p.vy = (float) Math.sin(angle) * speed - upBias;
            p.maxLife = 0.45f + (float) Math.random() * 0.4f;
            p.life = p.maxLife;
            p.size = 4f + (float) Math.random() * 5f;
            p.color = color;
        }
    }

    /** Confetti burst for level-win celebrations. */
    public void confetti(float cx, float cy, int[] palette, int count) {
        int n = Math.min(count, pool.length);
        for (int i = 0; i < n; i++) {
            Particle p = pool[next];
            next = (next + 1) % pool.length;
            float angle = -1.57f + ((float) Math.random() - 0.5f) * 2.2f;
            float speed = 300f + (float) Math.random() * 500f;
            p.active = true;
            p.x = cx + ((float) Math.random() - 0.5f) * 120f;
            p.y = cy;
            p.vx = (float) Math.cos(angle) * speed;
            p.vy = (float) Math.sin(angle) * speed;
            p.maxLife = 0.8f + (float) Math.random() * 0.6f;
            p.life = p.maxLife;
            p.size = 5f + (float) Math.random() * 6f;
            p.color = palette.length > 0 ? palette[(int) (Math.random() * palette.length)] : 0xFFFFFFFF;
        }
    }

    public void draw(Canvas canvas, Paint paint) {
        for (Particle p : pool) {
            if (!p.active) continue;
            paint.setColor(p.color);
            paint.setAlpha((int) Math.min(255f, (p.life / p.maxLife) * 255f));
            canvas.drawRect(p.x, p.y, p.x + p.size, p.y + p.size, paint);
        }
        paint.setAlpha(255);
    }
}

/** Small floating texts ("+230", "COMBO x3!", rewards). */
class FloatingTextSystem {

    public static class Item {
        public boolean active;
        public String text = "";
        public float x;
        public float y;
        public float life;
        public float maxLife = 1f;
        public int color;
        public float size = 22f;
    }

    private final Item[] pool = new Item[16];
    private int next;

    public FloatingTextSystem() {
        for (int i = 0; i < pool.length; i++) pool[i] = new Item();
    }

    public void update(float dt) {
        for (Item t : pool) {
            if (!t.active) continue;
            t.life -= dt;
            if (t.life <= 0f) { t.active = false; continue; }
            t.y -= 55f * dt;
        }
    }

    /** Deactivates every floating text (used when a game restarts). */
    public void clear() {
        for (Item t : pool) t.active = false;
    }

    public void spawn(String text, float x, float y, int color, float size, float duration) {
        Item t = pool[next];
        next = (next + 1) % pool.length;
        t.active = true;
        t.text = text;
        t.x = x; t.y = y;
        t.maxLife = duration; t.life = duration;
        t.color = color;
        t.size = size;
    }

    public void draw(Canvas canvas, Paint paint) {
        Paint.Align oldAlign = paint.getTextAlign();
        paint.setTextAlign(Paint.Align.CENTER);
        for (Item t : pool) {
            if (!t.active) continue;
            paint.setColor(t.color);
            paint.setAlpha((int) Math.min(255f, (t.life / t.maxLife) * 255f));
            paint.setTextSize(t.size);
            canvas.drawText(t.text, t.x, t.y, paint);
        }
        paint.setTextAlign(oldAlign);
        paint.setAlpha(255);
    }
}

/**
 * Pooled record of a line-clear event so the renderer can draw the
 * "flash + scale down" animation of the vanishing cells. Reused slots mean
 * no per-move allocation churn.
 */
class ClearFxPool {

    public static class Fx {
        public boolean active;
        public float start;
        public int count;
        public int lines;
        public final int[] r = new int[96];
        public final int[] c = new int[96];
        public final int[] color = new int[96];
        public final boolean[] vanish = new boolean[96]; // false = ice shell break (block remains)
        public final boolean[] rows = new boolean[8];    // full rows (for the line flash bar)
        public final boolean[] cols = new boolean[8];
    }

    // Public so the renderer can iterate without allocating lists per frame.
    public final Fx[] pool = new Fx[6];
    private int next;

    public ClearFxPool() {
        for (int i = 0; i < pool.length; i++) pool[i] = new Fx();
    }

    public void add(Board.ClearResult clr, float now) {
        Fx fx = pool[next];
        next = (next + 1) % pool.length;
        fx.active = true;
        fx.start = now;
        fx.lines = clr.lines;
        System.arraycopy(clr.rowsCleared, 0, fx.rows, 0, 8);
        System.arraycopy(clr.colsCleared, 0, fx.cols, 0, 8);
        fx.count = Math.min(clr.preCount, fx.r.length);
        for (int i = 0; i < fx.count; i++) {
            fx.r[i] = clr.preR[i]; fx.c[i] = clr.preC[i];
            fx.color[i] = clr.preColor[i]; fx.vanish[i] = clr.preVanish[i];
        }
    }

    public void update(float now) {
        for (Fx fx : pool) if (fx.active && now - fx.start > CLEAR_DURATION) fx.active = false;
    }

    /** Deactivates every clear effect (used when a game restarts). */
    public void clear() {
        for (Fx fx : pool) fx.active = false;
    }

    public static final float FLASH = 0.12f;   // white flash phase
    public static final float SCALE = 0.22f;   // scale-down phase
    public static final float CLEAR_DURATION = FLASH + SCALE; // 0.34f
}

/** Pooled "pop" animation for freshly placed piece cells. */
class PlacementFxPool {

    public static class Fx {
        public boolean active;
        public float start;
        public float scale = 1f;
        public int count;
        public final int[] r = new int[8];
        public final int[] c = new int[8];
        public final int[] color = new int[8];
    }

    // Public so the renderer can iterate without allocating lists per frame.
    public final Fx[] pool = new Fx[4];
    private int next;

    public PlacementFxPool() {
        for (int i = 0; i < pool.length; i++) pool[i] = new Fx();
    }

    public void add(Piece piece, int r0, int c0, float now) {
        Fx fx = pool[next];
        next = (next + 1) % pool.length;
        fx.active = true;
        fx.start = now;
        int[] cs = piece.shape.cells;
        fx.count = piece.shape.size;
        int i = 0;
        int n = 0;
        while (i < cs.length && n < fx.r.length) {
            fx.r[n] = r0 + cs[i]; fx.c[n] = c0 + cs[i + 1]; fx.color[n] = piece.colorIndex;
            n++; i += 2;
        }
        fx.count = n;
    }

    public void update(float now) {
        for (Fx fx : pool) {
            if (!fx.active) continue;
            float t = (now - fx.start) / DURATION;
            if (t >= 1f) { fx.active = false; continue; }
            fx.scale = easeOutBack(t);
        }
    }

    /** Deactivates every placement effect (used when a game restarts). */
    public void clear() {
        for (Fx fx : pool) fx.active = false;
    }

    public static final float DURATION = 0.18f;

    /** Slight overshoot for the squash & stretch pop-in. */
    public static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float x = Math.max(0f, Math.min(1f, t));
        float u = x - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }
}
