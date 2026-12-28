package dev.kzdtn.booster;

import java.util.Arrays;

/**
 * Samples world-render frame intervals without allocating on the render path.
 * The rolling percentile is calculated only when adaptive control requests it.
 */
public final class FramePacingMonitor {
    private static final int WINDOW_SIZE = 60;
    private static final long MAX_VALID_INTERVAL_NANOS = 1_000_000_000L;
    private static final double NANOS_TO_MILLIS = 1_000_000.0;

    private static final double[] FRAME_TIMES_MS = new double[WINDOW_SIZE];
    // Reused scratch space: snapshots are requested by adaptive control and F6.
    private static final double[] SORT_BUFFER = new double[WINDOW_SIZE];
    private static long lastFrameNanos;
    private static int sampleCount;
    private static int writeIndex;
    private static double emaFrameTimeMs;

    private FramePacingMonitor() {}

    /** Called once at the end of each world main render pass. */
    public static void onWorldFrame() {
        long now = System.nanoTime();
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now;
            return;
        }

        long delta = now - lastFrameNanos;
        lastFrameNanos = now;

        // Ignore pauses, loading screens and debugger stalls; they are not
        // representative of steady-state frame pacing.
        if (delta <= 0L || delta > MAX_VALID_INTERVAL_NANOS) return;

        double frameTimeMs = delta / NANOS_TO_MILLIS;
        FRAME_TIMES_MS[writeIndex] = frameTimeMs;
        writeIndex = (writeIndex + 1) % WINDOW_SIZE;
        if (sampleCount < WINDOW_SIZE) sampleCount++;

        emaFrameTimeMs = emaFrameTimeMs == 0.0
                ? frameTimeMs
                : emaFrameTimeMs * 0.90 + frameTimeMs * 0.10;
    }

    /** Prevents a previous world's frame times affecting the next world. */
    public static void reset() {
        lastFrameNanos = 0L;
        sampleCount = 0;
        writeIndex = 0;
        emaFrameTimeMs = 0.0;
        Arrays.fill(FRAME_TIMES_MS, 0.0);
    }

    public static Snapshot snapshot() {
        if (sampleCount == 0) return new Snapshot(0, 0.0, 0.0);

        // Avoid allocating a new array whenever adaptive control reads P95.
        System.arraycopy(FRAME_TIMES_MS, 0, SORT_BUFFER, 0, sampleCount);
        Arrays.sort(SORT_BUFFER, 0, sampleCount);
        int percentileIndex = Math.min(sampleCount - 1,
                (int) Math.ceil(sampleCount * 0.95) - 1);
        return new Snapshot(sampleCount, emaFrameTimeMs, SORT_BUFFER[percentileIndex]);
    }

    public static String summary() {
        Snapshot value = snapshot();
        if (value.samples() == 0) return "Frame pacing warming up";
        return String.format(java.util.Locale.ROOT,
                "Frame %.1f ms | P95 %.1f ms (%d)",
                value.emaFrameTimeMs(), value.p95FrameTimeMs(), value.samples());
    }

    public record Snapshot(int samples, double emaFrameTimeMs, double p95FrameTimeMs) {}
}
