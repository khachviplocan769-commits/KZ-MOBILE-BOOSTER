package dev.kzdtn.booster;

/**
 * Measures CPU time spent draining the pending chunk upload queue.
 * This is CPU-side upload submission time, not GPU execution time.
 */
public final class ChunkUploadMonitor {
    private static final double TO_MILLIS = 1_000_000.0;
    private static final int WINDOW_SIZE = 20;
    private static final double[] SAMPLES = new double[WINDOW_SIZE];

    private static long startedAtNanos;
    private static int count;
    private static int index;
    private static double emaMillis;
    private static double latestMillis;

    private ChunkUploadMonitor() {}

    public static void begin() {
        startedAtNanos = System.nanoTime();
    }

    public static void end() {
        long started = startedAtNanos;
        if (started == 0L) return;
        startedAtNanos = 0L;

        double elapsed = Math.max(0L, System.nanoTime() - started) / TO_MILLIS;
        latestMillis = elapsed;
        emaMillis = emaMillis == 0.0 ? elapsed : emaMillis * 0.85 + elapsed * 0.15;
        SAMPLES[index] = elapsed;
        index = (index + 1) % WINDOW_SIZE;
        if (count < WINDOW_SIZE) count++;
    }

    /** Clears measurements when the active client world changes. */
    public static void reset() {
        startedAtNanos = 0L;
        count = 0;
        index = 0;
        emaMillis = 0.0;
        latestMillis = 0.0;
        java.util.Arrays.fill(SAMPLES, 0.0);
    }

    public static Snapshot snapshot() {
        double peak = 0.0;
        for (int i = 0; i < count; i++) peak = Math.max(peak, SAMPLES[i]);
        return new Snapshot(count, latestMillis, emaMillis, peak);
    }

    public static String summary() {
        Snapshot value = snapshot();
        if (value.samples() == 0) return "Chunk upload timing warming up";
        return String.format(java.util.Locale.ROOT,
                "Chunk upload %.2f ms | EMA %.2f ms | Peak %.2f ms",
                value.latestMillis(), value.emaMillis(), value.peakMillis());
    }

    public record Snapshot(int samples, double latestMillis, double emaMillis, double peakMillis) {}
}
