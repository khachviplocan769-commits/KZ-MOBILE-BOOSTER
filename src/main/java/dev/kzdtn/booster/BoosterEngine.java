package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;

/**
 * Owns the desired render settings. SceneWorkloadController applies temporary
 * scene caps on top, so adaptive and scene control never fight over the options.
 */
public final class BoosterEngine {
    private static boolean applied;
    private static int lowSamples;
    private static int highSamples;
    private static int pressureSamples;
    private static int targetRenderDistance = 8;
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

    public static void apply(Minecraft client, boolean announce) {
        if (client == null || client.options == null) return;

        targetRenderDistance = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeRenderDistance
                : BoosterConfig.performanceRenderDistance;
        targetEntityScale = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeEntityDistance
                : BoosterConfig.performanceEntityDistance;

        client.options.renderDistance().set(targetRenderDistance);
        client.options.entityDistanceScaling().set(targetEntityScale);
        applyExtremeParticleSetting(client);

        lowSamples = 0;
        highSamples = 0;
        pressureSamples = 0;
        applied = true;
        SceneWorkloadController.reset();

        if (announce) {
            KZMobileBooster.notifyPlayer(client,
                    "Profile: " + BoosterConfig.profile + " | Render distance: " + targetRenderDistance);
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

        if (pressureSamples >= 2 || lowSamples >= 2) {
            targetRenderDistance = Math.max(BoosterConfig.adaptiveMinRenderDistance,
                    targetRenderDistance - 1);
            targetEntityScale = Math.max(BoosterConfig.adaptiveMinEntityDistance,
                    targetEntityScale - 0.05);
            pressureSamples = 0;
            lowSamples = 0;
            return;
        }

        // Recovery is deliberately slower to prevent oscillation.
        if (highSamples >= 5) {
            targetRenderDistance = Math.min(BoosterConfig.performanceRenderDistance,
                    targetRenderDistance + 1);
            targetEntityScale = Math.min(BoosterConfig.performanceEntityDistance,
                    targetEntityScale + 0.025);
            highSamples = 0;
        }
    }

    static int targetRenderDistance() {
        return targetRenderDistance;
    }

    static double targetEntityScale() {
        return targetEntityScale;
    }
}
