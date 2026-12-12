package com.mobodevs.blockbrain;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Sound effect identifiers. */
final class Sfx {

    public static final int TAP = 0;
    public static final int PLACE = 1;
    public static final int INVALID = 2;
    public static final int CLEAR = 3;      // arpeggio, length scales with combo/lines
    public static final int STONE = 4;
    public static final int ICE = 5;
    public static final int BOMB = 6;
    public static final int POWERUP = 7;
    public static final int WIN = 8;
    public static final int GAME_OVER = 9;
    public static final int STAR = 10;
    public static final int DAILY = 11;
    public static final int PICKUP = 12;
    public static final int START = 13;
}

/**
 * All sound effects are synthesized in code (sine/noise buffers) and played
 * through short-lived AudioTrack instances on a dedicated handler thread —
 * no audio files, no external libraries. Allocations only happen when a
 * sound is actually triggered, never in the draw loop.
 */
public class SoundManager {

    private final Context context;
    private final Prefs prefs;

    private final int rate = 22050;
    private final Context appContext;
    private final HandlerThread thread = new HandlerThread("blockbrain-sfx");
    private final Handler handler;
    private final java.util.HashMap<Integer, short[]> cache = new java.util.HashMap<>();

    public SoundManager(Context context, Prefs prefs) {
        this.context = context;
        this.prefs = prefs;
        appContext = context.getApplicationContext();
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    public void play(int sfx) {
        play(sfx, 0);
    }

    @SuppressWarnings("deprecation")
    public void play(int sfx, int intensity) {
        if (!prefs.getSoundOn()) return;
        handler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    short[] data = cached(sfx, intensity);
                    int minBuf = AudioTrack.getMinBufferSize(
                        rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    if (minBuf <= 0) minBuf = data.length * 2;
                    AudioTrack track = new AudioTrack(
                        AudioManager.STREAM_MUSIC, rate,
                        AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                        Math.max(data.length * 2, minBuf), AudioTrack.MODE_STREAM
                    );
                    if (Build.VERSION.SDK_INT >= 23) {
                        track.write(data, 0, data.length, AudioTrack.WRITE_BLOCKING);
                    } else {
                        track.write(data, 0, data.length);
                    }
                    track.play();
                    long durationMs = data.length * 1000L / rate;
                    handler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try { track.stop(); } catch (IllegalStateException e) { }
                            try { track.release(); } catch (Throwable e) { }
                        }
                    }, durationMs + 60);
                } catch (Throwable e) {
                    // Never let audio issues crash the game.
                }
            }
        });
    }

    public void release() {
        handler.removeCallbacksAndMessages(null);
        thread.quitSafely();
    }

    // ------------------------------------------------------------ synthesis

    private short[] cached(int sfx, int intensity) {
        int key = sfx * 8 + intensity;
        short[] cached = cache.get(key);
        if (cached != null) return cached;
        short[] synth = synth(sfx, intensity);
        cache.put(key, synth);
        return synth;
    }

    private short[] synth(int sfx, int intensity) {
        switch (sfx) {
            case Sfx.TAP:
                return tone(1250.0, 45, 2.2, 0.5);
            case Sfx.PICKUP:
                return tone(880.0, 55, 1.8, 0.45);
            case Sfx.PLACE:
                return mix(tone(300.0, 70, 2.5, 0.85), tone(150.0, 60, 2.0, 0.6));
            case Sfx.INVALID:
                return mix(tone(150.0, 130, 1.2, 0.6), tone(158.0, 130, 1.2, 0.35));
            case Sfx.CLEAR: {
                // Rising arpeggio; more lines / higher combo = more + higher notes.
                double[] base = { 523.25, 659.25, 783.99, 987.77, 1174.66, 1318.51 };
                int n = Math.min(2 + intensity, base.length);
                double[] notes = new double[n];
                for (int i = 0; i < n; i++) {
                    notes[i] = base[i] * (1.0 + 0.06 * intensity);
                }
                return melody(notes, 85, 0.75);
            }
            case Sfx.STONE:
                return mix(tone(95.0, 160, 1.6, 0.9), noise(120, 2.5, 0.35));
            case Sfx.ICE:
                return mix(tone(1450.0, 90, 1.6, 0.5), tone(1900.0, 70, 2.0, 0.3));
            case Sfx.BOMB:
                return mix(noise(280, 3.0, 0.9), tone(65.0, 280, 1.8, 0.8));
            case Sfx.POWERUP:
                return sweep(420.0, 980.0, 170, 0.6);
            case Sfx.WIN:
                return melody(new double[] { 523.25, 659.25, 783.99, 1046.5 }, 130, 0.7);
            case Sfx.GAME_OVER:
                return melody(new double[] { 440.0, 349.23, 261.63 }, 190, 0.6);
            case Sfx.STAR:
                return mix(tone(1318.5, 160, 1.6, 0.55), tone(1975.5, 120, 2.0, 0.25));
            case Sfx.DAILY:
                return melody(new double[] { 1046.5, 1318.5 }, 110, 0.6);
            case Sfx.START:
                return melody(new double[] { 698.46, 830.61, 987.77 }, 100, 0.75);
            default:
                return tone(1000.0, 40, 2.0, 0.4);
        }
    }

    /** Pure sine with a fast attack and a power-law decay envelope. */
    private short[] tone(double freq, int ms, double decay, double vol) {
        int n = ms * rate / 1000;
        short[] out = new short[n];
        int attack = (int) (rate * 0.004);
        attack = Math.max(1, attack);
        double durSec = ms / 1000.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) rate;
            double env = Math.pow(1.0 - t / durSec, decay);
            if (i < attack) env *= (double) i / attack;
            out[i] = (short) (Math.sin(2 * Math.PI * freq * t) * env * vol * 32767.0);
        }
        return out;
    }

    /** Rising pitch sweep, handy for power-up sounds. */
    private short[] sweep(double f0, double f1, int ms, double vol) {
        int n = ms * rate / 1000;
        short[] out = new short[n];
        int attack = (int) (rate * 0.005);
        attack = Math.max(1, attack);
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = (double) i / n;
            double f = f0 + (f1 - f0) * t;
            phase += 2 * Math.PI * f / rate;
            double env = 1.0 - t * t;
            if (i < attack) env *= (double) i / attack;
            out[i] = (short) (Math.sin(phase) * env * vol * 32767.0);
        }
        return out;
    }

    /** Decaying white-noise burst (explosions, rubble). */
    private short[] noise(int ms, double decay, double vol) {
        int n = ms * rate / 1000;
        short[] out = new short[n];
        double durSec = ms / 1000.0;
        int seed = 0x2545F491;
        for (int i = 0; i < n; i++) {
            double t = i / (double) rate;
            double env = Math.pow(1.0 - t / durSec, decay);
            seed = seed * 1664525 + 1013904223;
            int sample = (int) (((seed >> 16) & 0xFFFF) / 32768.0 - 1.0);
            out[i] = (short) (sample * env * vol * 32767.0);
        }
        return out;
    }

    /** Sequential short notes (little melodies). */
    private short[] melody(double[] notes, int noteMs, double vol) {
        int noteLen = noteMs * rate / 1000;
        short[] out = new short[noteLen * notes.length];
        for (int k = 0; k < notes.length; k++) {
            short[] note = tone(notes[k], noteMs, 1.6, vol);
            System.arraycopy(note, 0, out, k * noteLen, noteLen);
        }
        return out;
    }

    /** Overlays two sample buffers (zero-padded to the longer one). */
    private short[] mix(short[] a, short[] b) {
        int n = Math.max(a.length, b.length);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            int s = Math.max(-32767, Math.min(32767, x + y));
            out[i] = (short) s;
        }
        return out;
    }

    // -------------------------------------------------------------- haptics

    public void vibrate(long ms) {
        if (!prefs.getVibrateOn()) return;
        Vibrator vibrator = (Vibrator) appContext.getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vibrator.vibrate(ms);
        }
    }
}
