package dev.kzdtn.booster;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight client-side telemetry. It deliberately avoids reflection,
 * native hooks and background polling threads.
 */
public final class DeviceTelemetry {
    private static final Runtime RUNTIME = Runtime.getRuntime();
    private static final List<GarbageCollectorMXBean> GC_BEANS = loadGcBeans();

    private static List<GarbageCollectorMXBean> loadGcBeans() {
        // Some Android/Pojav runtimes expose only part of java.lang.management.
        // Keep telemetry optional so an unsupported MXBean cannot crash startup.
        try {
            return ManagementFactory.getGarbageCollectorMXBeans();
        } catch (RuntimeException | LinkageError ignored) {
            return List.of();
        }
    }

    private static long lastGcMillis = -1L;
    private static long lastSampleNanos = System.nanoTime();
    private static long lastGcDeltaMillis;

    private DeviceTelemetry() {}

    public static Snapshot sample(int fps) {
        long now = System.nanoTime();
        long gcTotal = 0L;
        for (GarbageCollectorMXBean bean : GC_BEANS) {
            try {
                long time = bean.getCollectionTime();
                if (time > 0L) gcTotal += time;
            } catch (RuntimeException | LinkageError ignored) {
                // A partially supported Android MXBean must not break sampling.
            }
        }

        if (lastGcMillis >= 0L) {
            lastGcDeltaMillis = Math.max(0L, gcTotal - lastGcMillis);
        }
        long elapsed = Math.max(1L, (now - lastSampleNanos) / 1_000_000L);
        lastGcMillis = gcTotal;
        lastSampleNanos = now;

        long used = RUNTIME.totalMemory() - RUNTIME.freeMemory();
        long committed = RUNTIME.totalMemory();
        long max = RUNTIME.maxMemory();
        double heapPressure = max > 0L ? (double) used / max : 0.0;
        int cores = Math.max(1, RUNTIME.availableProcessors());
        String os = System.getProperty("os.name", "unknown").toLowerCase(Locale.ROOT);
        boolean android = os.contains("android") || System.getProperty("java.runtime.name", "")
                .toLowerCase(Locale.ROOT).contains("android");

        return new Snapshot(fps, used, committed, max, heapPressure,
                lastGcDeltaMillis, elapsed, cores, android);
    }

    public record Snapshot(
            int fps,
            long usedHeapBytes,
            long committedHeapBytes,
            long maxHeapBytes,
            double heapPressure,
            long gcTimeDeltaMillis,
            long sampleIntervalMillis,
            int logicalCores,
            boolean androidRuntime
    ) {
        public String summary() {
            return "FPS " + fps
                    + " | Heap " + formatMiB(usedHeapBytes) + "/" + formatMiB(maxHeapBytes) + " MiB"
                    + " | GC +" + gcTimeDeltaMillis + " ms/" + formatSeconds(sampleIntervalMillis) + "s"
                    + " | CPU cores " + logicalCores
                    + (androidRuntime ? " | Android runtime" : "");
        }

        private static long formatMiB(long bytes) {
            return bytes / (1024L * 1024L);
        }

        private static String formatSeconds(long millis) {
            return String.format(Locale.ROOT, "%.1f", millis / 1000.0);
        }
    }
}
