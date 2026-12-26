package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;

/**
 * KZ's adaptive controller: conservative, hysteresis-based and client-only.
 * It changes visual workload settings only; it never removes world entities.
 */
public final class BoosterEngine {
    private static boolean applied;
    private static int lowSamples;
    private static int highSamples;
    private static int pressureSamples;
    private static DeviceTelemetry.Snapshot latest;

    private BoosterEngine() {}

    public static boolean needsApply() {
        return !applied;
    }

    public static DeviceTelemetry.Snapshot latestTelemetry() {
        return latest;
    }

    public static void apply(Minecraft client, boolean announce) {
        if (client == null || client.options == null) return;

        int distance = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeRenderDistance
                : BoosterConfig.performanceRenderDistance;
        double entityScale = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeEntityDistance
                : BoosterConfig.performanceEntityDistance;

        client.options.renderDistance().set(distance);
        client.options.entityDistanceScaling().set(entityScale);
        if (BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                && BoosterConfig.minimalParticlesInExtreme) {
            client.options.particles().set(ParticleStatus.MINIMAL);
        }

        lowSamples = 0;
        highSamples = 0;
        pressureSamples = 0;
        applied = true;

        if (announce) {
            KZMobileBooster.notifyPlayer(client,
                    "Profile: " + BoosterConfig.profile + " | Render distance: " + distance);
        }
    }

    /** Called every 100 client ticks (approximately five seconds at 20 TPS). */
    public static void tickAdaptive(Minecraft client) {
        if (client == null || client.player == null || client.options == null) return;

        latest = DeviceTelemetry.sample(client.getFps());
        if (!BoosterConfig.adaptive) return;

        int fps = latest.fps();
        if (fps <= 0) return;

        boolean lowFps = fps < BoosterConfig.targetFps - 7;
        boolean highFps = fps > BoosterConfig.targetFps + 12;
        boolean memoryPressure = latest.heapPressure() >= 0.88
                || latest.gcTimeDeltaMillis() >= 250L;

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

        if (memoryPressure) pressureSamples++;
        else pressureSamples = Math.max(0, pressureSamples - 1);

        int currentDistance = client.options.renderDistance().get();
        double currentEntityScale = client.options.entityDistanceScaling().get();

        // Heap/GC pressure is a stronger signal than a single FPS fluctuation.
        if (pressureSamples >= 2) {
            setRenderDistance(client, Math.max(BoosterConfig.adaptiveMinRenderDistance,
                    currentDistance - 1));
            client.options.entityDistanceScaling().set(Math.max(
                    BoosterConfig.adaptiveMinEntityDistance, currentEntityScale - 0.05));
            pressureSamples = 0;
            lowSamples = 0;
            return;
        }

        // Require sustained low FPS before reducing visual workload.
        if (lowSamples >= 2) {
            setRenderDistance(client, Math.max(BoosterConfig.adaptiveMinRenderDistance,
                    currentDistance - 1));
            client.options.entityDistanceScaling().set(Math.max(
                    BoosterConfig.adaptiveMinEntityDistance, currentEntityScale - 0.05));
            lowSamples = 0;
            return;
        }

        // Recovery is deliberately slower to prevent oscillation.
        if (highSamples >= 5) {
            setRenderDistance(client, Math.min(BoosterConfig.performanceRenderDistance,
                    currentDistance + 1));
            client.options.entityDistanceScaling().set(Math.min(
                    BoosterConfig.performanceEntityDistance, currentEntityScale + 0.025));
            highSamples = 0;
        }
    }

    private static void setRenderDistance(Minecraft client, int distance) {
        int safeDistance = Math.max(2, Math.min(32, distance));
        if (client.options.renderDistance().get() != safeDistance) {
            client.options.renderDistance().set(safeDistance);
        }
    }
}
