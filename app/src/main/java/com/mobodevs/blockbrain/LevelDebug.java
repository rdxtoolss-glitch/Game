package com.mobodevs.blockbrain;

import android.os.Process;
import android.util.Log;

public class LevelDebug {

    private static final String TAG = "BlockBrainLevels";
    public static final long TIME_BUDGET_MS = 300L;

    public static void logCurve() {
        int[] levels = { 1, 4, 50, 100, 500, 1000 };
        for (int level : levels) {
            LevelDef def = LevelManager.level(level - 1);
            int prefilled = 0;
            int[] cells = def.cells;
            for (int v : cells) { if (v != Cell.EMPTY) prefilled++; }
            long hash = 0x811c9dc5L;
            for (int v : cells) { hash = (hash ^ (v & 0xff)) * 0x01000193L; hash = (hash ^ ((v >> 8) & 0xff)) * 0x01000193L; }
            for (int q : def.queue) {
                hash = (hash ^ (q & 0xff)) * 0x01000193L;
                hash = (hash ^ ((q >> 8) & 0xff)) * 0x01000193L;
            }
            Log.i(TAG, "CURVE level=" + level + " hash=" + hash + " " + new LevelGenerator.Params(level).describe()
                + " | goal=" + Goal.name(def.goalType) + ":" + def.goalCount
                + (def.isMixed() ? " + " + Goal.name(def.goalType2) + ":" + def.goalCount2 : "")
                + " solution=" + def.solutionMoves + " moves moveLimit=" + def.moveLimit
                + " prefilled=" + prefilled + " queue=" + def.queue.length + " dfsVerified=" + def.dfsVerified);
        }
    }

    public interface ProgressCallback { void onProgress(int level); }

    public interface VerifyDoneCallback { void onDone(long ms, int fails, int slow); }

    public static void verifyAll(final ProgressCallback onProgress, final VerifyDoneCallback onDone) {
        final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                logCurve();
                int failures = 0;
                int slow = 0;
                long start = System.currentTimeMillis();
                long t0 = start;
                for (int level = 1; level <= LevelGenerator.MAX_LEVEL; level++) {
                    long t = System.nanoTime();
                    LevelDef def = LevelManager.level(level - 1);
                    long ms = (System.nanoTime() - t) / 1_000_000L;
                    if (!def.dfsVerified) { failures++; Log.w(TAG, "DFS-UNCONFIRMED level=" + level + " (replay-verified only)"); }
                    if (ms > TIME_BUDGET_MS) { slow++; Log.w(TAG, "SLOW generation level=" + level + " took " + ms + "ms (budget " + TIME_BUDGET_MS + "ms)"); }
                    if (level % 100 == 0) {
                        Log.i(TAG, "verify progress " + level + "/1000, " + (System.currentTimeMillis() - t0) + "ms total");
                        if (onProgress != null) {
                            final int doneLevel = level;
                            ui.post(new Runnable() {
                                @Override public void run() { onProgress.onProgress(doneLevel); }
                            });
                        }
                    }
                }
                long total = System.currentTimeMillis() - t0;
                Log.i(TAG, "VERIFY DONE: 1000 levels in " + total + "ms, dfsUnconfirmed=" + failures + ", slow=" + slow);
                if (onDone != null) {
                    final int unconfirmed = failures;
                    final int slowLevels = slow;
                    ui.post(new Runnable() {
                        @Override public void run() { onDone.onDone(total, unconfirmed, slowLevels); }
                    });
                }
            }
        });
        thread.setName("BlockBrainLevelVerify");
        thread.start();
    }
}
