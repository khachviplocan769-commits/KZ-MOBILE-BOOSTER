package dev.kzdtn.booster;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

public final class KZMobileBooster implements ClientModInitializer {
    public static final String MOD_ID = "kz_mobile_booster";
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(MOD_ID, "controls"));
    private static KeyMapping cycleProfileKey;
    private static KeyMapping toggleAdaptiveKey;
    private static KeyMapping diagnosticsKey;
    private int ticks;
    private int chunkQueueTicks;
    private Level monitoredLevel;

    @Override
    public void onInitializeClient() {
        BoosterConfig.load();
        WorldRenderEvents.END_MAIN.register(context -> FramePacingMonitor.onWorldFrame());
        cycleProfileKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.kz_mobile_booster.cycle_profile", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F8, CATEGORY));
        toggleAdaptiveKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.kz_mobile_booster.toggle_adaptive", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F7, CATEGORY));
        diagnosticsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.kz_mobile_booster.diagnostics", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F6, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != monitoredLevel) {
                monitoredLevel = client.level;
                FramePacingMonitor.reset();
                ChunkUploadMonitor.reset();
                ChunkQueueMonitor.reset();
                chunkQueueTicks = 0;
                BoosterEngine.resetWorldHistory();
                SceneWorkloadController.resetWorld();
            }

            while (cycleProfileKey.consumeClick()) {
                BoosterConfig.cycleProfile();
                BoosterEngine.apply(client, true);
            }
            while (toggleAdaptiveKey.consumeClick()) {
                BoosterConfig.adaptive = !BoosterConfig.adaptive;
                BoosterConfig.save();
                notifyPlayer(client, "Adaptive mode: " + (BoosterConfig.adaptive ? "ON" : "OFF"));
            }
            while (diagnosticsKey.consumeClick()) {
                DeviceTelemetry.Snapshot snapshot = BoosterEngine.latestTelemetry();
                String telemetry = snapshot == null
                        ? "Telemetry warming up"
                        : snapshot.summary();
                notifyPlayer(client, telemetry + " | " + FramePacingMonitor.summary()
                        + " | " + ChunkUploadMonitor.summary()
                        + " | " + SceneWorkloadController.diagnostics(client));
            }

            if (++chunkQueueTicks >= 20) {
                chunkQueueTicks = 0;
                ChunkQueueMonitor.tick(client);
            }
            if (++ticks >= 100) {
                ticks = 0;
                BoosterEngine.tickAdaptive(client);
            }
            if (client.player != null && BoosterEngine.needsApply()) {
                BoosterEngine.apply(client, false);
            }
            SceneWorkloadController.tick(client);
        });
    }

    public static void notifyPlayer(Minecraft client, String message) {
        if (client.player != null) {
            client.player.displayClientMessage(Component.literal("[KZ Booster] " + message), true);
        }
    }
}
