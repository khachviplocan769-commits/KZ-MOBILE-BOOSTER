package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.server.level.ParticleStatus;

/**
 * Owns adaptive entity settings. Render Distance remains entirely player-controlled.
 */
public final class BoosterEngine {
    private static boolean applied;
    private static int lowSamples;
    private static int highSamples;
    private static int pressureSamples;
    private static double targetEntityScale = 0.75;
    private static DeviceTelemetry.Snapshot latest;
    private static ParticleStatus particleStatusBeforeExtreme;
    private static boolean changedParticlesForExtreme;

    private BoosterEngine() {}

    public static boolean needsApply() {
        return !applied;
    }

    public static DeviceTelemetry.Snapshot latestTelemetry() {
        return latest;
    }

    /** Clear accumulated adaptive decisions without changing player options. */
    public static void resetWorldHistory() {
        lowSamples = 0;
        highSamples = 0;
        pressureSamples = 0;
        latest = null;
    }

    public static void apply(Minecraft client, boolean announce) {
        if (client == null || client.options == null) return;

        targetEntityScale = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeEntityDistance
                : BoosterConfig.performanceEntityDistance;

        client.options.entityDistanceScaling().set(targetEntityScale);
        applyExtremeParticleSetting(client);

        lowSamples = 0;
        highSamples = 0;
        pressureSamples = 0;
        applied = true;
        SceneWorkloadController.reset();

        if (announce) {
            KZMobileBooster.notifyPlayer(client,
                    "Profile: " + BoosterConfig.profile + " | Your Render Distance is unchanged");
        }
    }

    /**
     * Extreme can lower particle density, but the user's previous setting is
     * restored when leaving the profile or disabling the option.
     */
    private static void applyExtremeParticleSetting(Minecraft client) {
        boolean shouldUseMinimal = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                && BoosterConfig.minimalParticlesInExtreme;

        if (shouldUseMinimal) {
            if (!changedParticlesForExtreme) {
                particleStatusBeforeExtreme = client.options.particles().get();
                changedParticlesForExtreme = true;
            }
            if (client.options.particles().get() != ParticleStatus.MINIMAL) {
                client.options.particles().set(ParticleStatus.MINIMAL);
            }
            return;
        }

        if (changedParticlesForExtreme) {
            if (particleStatusBeforeExtreme != null) {
                client.options.particles().set(particleStatusBeforeExtreme);
            }
            particleStatusBeforeExtreme = null;
            changedParticlesForExtreme = false;
        }
    }

    /** Called every 100 client ticks (approximately five seconds at 20 TPS). */
    public static void tickAdaptive(Minecraft client) {
        if (client == null || client.player == null || client.options == null) return;

        latest = DeviceTelemetry.sample(client.getFps());
        if (!BoosterConfig.adaptive) return;

        int fps = latest.fps();
        if (fps <= 0) return;

        FramePacingMonitor.Snapshot framePacing = FramePacingMonitor.snapshot();
        double targetFrameBudgetMs = 1000.0 / BoosterConfig.targetFps;
        boolean frameStutter = framePacing.samples() >= 30
                && framePacing.p95FrameTimeMs() > targetFrameBudgetMs * 1.35;
        boolean lowFps = fps < BoosterConfig.targetFps - 7 || frameStutter;
        boolean highFps = fps > BoosterConfig.targetFps + 12
                && framePacing.samples() >= 30
                && framePacing.p95FrameTimeMs() < targetFrameBudgetMs * 1.10;
        boolean memoryPressure = latest.heapPressure() >= 0.88
                || latest.gcTimeDeltaMillis() >= 250L;

        /*
         * Chunk queues are sampled once per second by ChunkQueueMonitor and
         * adaptation consumes a rolling ten-second pressure window. This avoids
         * reacting to one transient queue spike. The policy only tunes entity
         * distance; it never alters chunk priority, render distance, or visibility.
         */
        ChunkUploadMonitor.Snapshot uploadTiming = ChunkUploadMonitor.snapshot();
        boolean uploadCpuPressure = uploadTiming.samples() >= 5
                && uploadTiming.emaMillis() >= 2.5;
        boolean chunkPressure = ChunkQueueMonitor.underSustainedPressure()
                || uploadCpuPressure;

        if (lowFps) {
            lowSamples++;
            highSamples = 0;
        } else if (highFps) {
            highSamples++;
            lowSamples = 0;
        } else {
            lowSamples = Math.max(0, lowSamples - 1);
            highSamples = Math.max(0, highSamples - 1);
        }

        if (memoryPressure || chunkPressure) pressureSamples++;
        else pressureSamples = Math.max(0, pressureSamples - 1);

        if (pressureSamples >= 2 || lowSamples >= 2) {
            targetEntityScale = Math.max(entityDistanceFloor(),
                    targetEntityScale - 0.05);
            pressureSamples = 0;
            lowSamples = 0;
            return;
        }

        // Recovery is deliberately slower to prevent oscillation.
        if (highSamples >= 5) {
            targetEntityScale = Math.min(entityDistanceCeiling(),
                    targetEntityScale + 0.025);
            highSamples = 0;
        }
    }

    private static double entityDistanceCeiling() {
        return BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeEntityDistance
                : BoosterConfig.performanceEntityDistance;
    }

    private static double entityDistanceFloor() {
        // A user-configured minimum must never exceed the active profile cap.
        return Math.min(BoosterConfig.adaptiveMinEntityDistance,
                entityDistanceCeiling());
    }

    static double targetEntityScale() {
        return targetEntityScale;
    }
}
