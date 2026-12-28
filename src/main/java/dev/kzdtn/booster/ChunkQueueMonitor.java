package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

/**
 * Samples chunk renderer queues once per second and detects sustained backlog.
 * Sampling is deliberately off the render-frame path.
 */
public final class ChunkQueueMonitor {
    private static final int WINDOW_SIZE = 10;
    private static final int REQUIRED_PRESSURE_SAMPLES = 3;
    private static final int[] COMPILE_QUEUES = new int[WINDOW_SIZE];
    private static final int[] UPLOAD_QUEUES = new int[WINDOW_SIZE];
    private static final int[] FREE_BUFFERS = new int[WINDOW_SIZE];

    private static int count;
    private static int index;
    private static int pressureSamples;
    private static int latestCompileQueue;
    private static int latestUploadQueue;
    private static int latestFreeBuffers;

    private ChunkQueueMonitor() {}

    /** Call approximately once per second from the client tick. */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.levelRenderer == null) return;

        SectionRenderDispatcher dispatcher = client.levelRenderer.getSectionRenderDispatcher();
        if (dispatcher == null) return;

        int compile = dispatcher.getCompileQueueSize();
        int upload = dispatcher.getToUpload();
        int free = dispatcher.getFreeBufferCount();

        latestCompileQueue = compile;
        latestUploadQueue = upload;
        latestFreeBuffers = free;

        boolean pressured = compile >= 48 || upload >= 8
                || (compile >= 16 && free <= 1);
        if (count == WINDOW_SIZE && isPressureAt(index)) pressureSamples--;

        COMPILE_QUEUES[index] = compile;
        UPLOAD_QUEUES[index] = upload;
        FREE_BUFFERS[index] = free;
        if (pressured) pressureSamples++;
        index = (index + 1) % WINDOW_SIZE;
        if (count < WINDOW_SIZE) count++;
    }

    private static boolean isPressureAt(int slot) {
        return COMPILE_QUEUES[slot] >= 48 || UPLOAD_QUEUES[slot] >= 8
                || (COMPILE_QUEUES[slot] >= 16 && FREE_BUFFERS[slot] <= 1);
    }

    public static boolean underSustainedPressure() {
        return count >= REQUIRED_PRESSURE_SAMPLES
                && pressureSamples >= REQUIRED_PRESSURE_SAMPLES;
    }

    public static String summary() {
        if (count == 0) return "Chunk queues warming up";
        return "Chunk queues compile " + latestCompileQueue
                + " | upload " + latestUploadQueue
                + " | buffers " + latestFreeBuffers
                + " | pressure " + pressureSamples + "/" + count;
    }

    /** Clear samples so a previous world's queue backlog cannot leak forward. */
    public static void reset() {
        count = 0;
        index = 0;
        pressureSamples = 0;
        latestCompileQueue = 0;
        latestUploadQueue = 0;
        latestFreeBuffers = 0;
        java.util.Arrays.fill(COMPILE_QUEUES, 0);
        java.util.Arrays.fill(UPLOAD_QUEUES, 0);
        java.util.Arrays.fill(FREE_BUFFERS, 0);
    }
}
