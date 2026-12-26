package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;

public final class BoosterEngine {
    private static boolean applied;
    private static int lowSamples;
    private static int highSamples;
    private BoosterEngine() {}

    public static boolean needsApply() { return !applied; }

    public static void apply(Minecraft client, boolean announce) {
        if (client == null || client.options == null) return;
        int distance = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeRenderDistance : BoosterConfig.performanceRenderDistance;
        double entityScale = BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                ? BoosterConfig.extremeEntityDistance : BoosterConfig.performanceEntityDistance;
        client.options.renderDistance().set(distance);
        client.options.entityDistanceScaling().set(entityScale);
        if (BoosterConfig.profile == BoosterConfig.Profile.EXTREME
                && BoosterConfig.minimalParticlesInExtreme) {
            client.options.particles().set(ParticleStatus.MINIMAL);
        }
        applied = true;
        if (announce) KZMobileBooster.notifyPlayer(client,
                "Profile: " + BoosterConfig.profile + " | Render distance: " + distance);
    }

    public static void tickAdaptive(Minecraft client) {
        if (!BoosterConfig.adaptive || client == null || client.player == null) return;
        int fps = client.getFps();
        if (fps <= 0) return;
        if (fps < BoosterConfig.targetFps - 8) {
            lowSamples++; highSamples = 0;
        } else if (fps > BoosterConfig.targetFps + 12) {
            highSamples++; lowSamples = 0;
        } else {
            lowSamples = Math.max(0, lowSamples - 1);
            highSamples = Math.max(0, highSamples - 1);
        }
        if (lowSamples >= 2) {
            client.options.renderDistance().set(Math.max(3, client.options.renderDistance().get() - 1));
            client.options.entityDistanceScaling().set(Math.max(.25,
                    client.options.entityDistanceScaling().get() - .10));
            lowSamples = 0;
        } else if (highSamples >= 5) {
            client.options.renderDistance().set(Math.min(BoosterConfig.performanceRenderDistance,
                    client.options.renderDistance().get() + 1));
            client.options.entityDistanceScaling().set(Math.min(BoosterConfig.performanceEntityDistance,
                    client.options.entityDistanceScaling().get() + .05));
            highSamples = 0;
        }
    }
}
