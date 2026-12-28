package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Applies scene-aware entity rendering adjustments without changing the
 * player's Render Distance.
 */
public final class SceneWorkloadController {
    private static int tickCounter;
    private static String sceneSummary = "Scene: waiting for world";
    private static int lastEntityCount;
    private static boolean crowdedSceneActive;
    private static int lastDroppedItemCount;
    private static double lastEntityPenalty;
    private static Boolean entityShadowsBeforeCrowd;
    private static Boolean lastAppliedEntityShadows;
    private static boolean entityShadowOverrideSuppressed;

    private SceneWorkloadController() {}

    /** Re-evaluate immediately after a profile or adaptive target reset. */
    public static void reset() {
        tickCounter = 9;
    }

    /** Clears scene and dropped-item state when the active world changes. */
    public static void resetWorld() {
        restoreEntityShadows(Minecraft.getInstance());
        tickCounter = 9;
        sceneSummary = "Scene: waiting for world";
        lastEntityCount = 0;
        crowdedSceneActive = false;
        lastDroppedItemCount = 0;
        lastEntityPenalty = 0.0;
    }

    public static String diagnostics(Minecraft client) {
        if (client == null || client.options == null) return sceneSummary;
        net.minecraft.client.renderer.chunk.SectionRenderDispatcher dispatcher =
                client.levelRenderer == null ? null
                        : client.levelRenderer.getSectionRenderDispatcher();
        int compileQueue = dispatcher == null ? 0 : dispatcher.getCompileQueueSize();
        int uploadQueue = dispatcher == null ? 0 : dispatcher.getToUpload();
        int freeBuffers = dispatcher == null ? 0 : dispatcher.getFreeBufferCount();

        return sceneSummary
                + " | Chunk queue " + compileQueue
                + " | Upload queue " + uploadQueue
                + " | Free buffers " + freeBuffers
                + " | Living " + lastEntityCount
                + " | Drops " + lastDroppedItemCount
                + " | RD " + client.options.renderDistance().get()
                + " | ED " + String.format(java.util.Locale.ROOT, "%.2f",
                    client.options.entityDistanceScaling().get())
                + " | Shadows " + (client.options.entityShadows().get() ? "ON" : "OFF")
                + " | Scene entity cap -"
                + String.format(java.util.Locale.ROOT, "%.2f", lastEntityPenalty);
    }

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null || client.options == null) {
            restoreEntityShadows(client);
            sceneSummary = "Scene: no world";
            lastEntityCount = 0;
            crowdedSceneActive = false;
            lastDroppedItemCount = 0;
            lastEntityPenalty = 0.0;
            return;
        }

        // Local scene classification is throttled to once per 10 client ticks;
        // there is no per-frame world/entity scan.
        if (++tickCounter < 10) return;
        tickCounter = 0;

        boolean inventoryOrMenu = client.screen != null;
        boolean elytraTravel = client.player.isFallFlying();
        boolean lookingAtGround = client.player.getXRot() >= 55.0F;
        boolean targetingLivingEntity = client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity;

        /*
         * Opening inventory/menu is itself a known high-cost scene on mobile.
         * Do not spend additional CPU walking the world's entity lists while
         * the GUI is open; entity scaling can be adjusted without a scan.
         */
        // Count entities around the player, not the whole dimension. A large
        // remote farm should not reduce rendering quality in an empty area.
        int entityCount = 0;
        int droppedItemCount = 0;
        if (!inventoryOrMenu) {
            var scanBox = client.player.getBoundingBox().inflate(32.0);
            if (BoosterConfig.smartDroppedItemCulling) {
                // One shared snapshot serves both crowd classification and loot density.
                var nearbyEntities = client.level.getEntitiesOfClass(Entity.class, scanBox);
                // Total local density is separate from living render targets.
                boolean denseEntityArea = nearbyEntities.size() >= 32;
                double lootScanRadiusSqr = 24.0 * 24.0;
                for (Entity entity : nearbyEntities) {
                    if (entity != client.player && entity instanceof LivingEntity) {
                        entityCount++;
                    }
                    if (denseEntityArea && entity instanceof ItemEntity
                            && entity.distanceToSqr(client.player) <= lootScanRadiusSqr) {
                        droppedItemCount++;
                    }
                }
            } else {
                // When loot culling is disabled, don't retrieve or iterate every
                // arrow, vehicle and item entity just to count living render targets.
                var nearbyLivingEntities = client.level.getEntitiesOfClass(
                        LivingEntity.class, scanBox);
                for (LivingEntity entity : nearbyLivingEntities) {
                    if (entity != client.player) entityCount++;
                }
            }
        }
        // Hysteresis avoids repeatedly toggling expensive entity shadows
        // when the nearby living-entity count fluctuates around one threshold.
        crowdedSceneActive = crowdedSceneActive
                ? entityCount >= 40
                : entityCount >= 48;
        boolean crowdedScene = crowdedSceneActive;
        updateEntityShadows(client, crowdedScene);
        boolean combatScene = targetingLivingEntity && entityCount >= 12;

        double entityPenalty = 0.0;

        if (inventoryOrMenu) {
            entityPenalty = Math.max(entityPenalty, 0.10);
        }
        if (crowdedScene) entityPenalty = Math.max(entityPenalty, 0.20);
        if (combatScene) entityPenalty = Math.max(entityPenalty, 0.15);
        if (elytraTravel) {
            entityPenalty = Math.max(entityPenalty, 0.10);
        }

        lastEntityCount = entityCount;
        lastDroppedItemCount = droppedItemCount;
        lastEntityPenalty = entityPenalty;
        sceneSummary = "Scene: "
                + (inventoryOrMenu ? "GUI " : "")
                + (crowdedScene ? "CROWD " : "")
                + (combatScene ? "COMBAT " : "")
                + (elytraTravel ? "ELYTRA " : "")
                + (lookingAtGround ? "GROUND" : "");
        if (sceneSummary.equals("Scene: ")) sceneSummary = "Scene: NORMAL";

        // Render Distance belongs to the player. Scene optimization must never
        // rewrite it: doing so causes range changes and repeated chunk reloads.
        // Scene penalties may lower entity distance, but must respect the
        // configured minimum for the active profile/adaptive controller.
        double targetEntityScale = Math.max(BoosterEngine.entityDistanceFloor(),
                BoosterEngine.targetEntityScale() - entityPenalty);

        double currentEntityScale = client.options.entityDistanceScaling().get();
        if (currentEntityScale > targetEntityScale) {
            // Ramp down in small steps instead of abruptly hiding a large
            // number of entities when a crowd suddenly enters the view.
            client.options.entityDistanceScaling().set(
                    Math.max(targetEntityScale, currentEntityScale - 0.05));
        } else if (currentEntityScale < targetEntityScale) {
            client.options.entityDistanceScaling().set(
                    Math.min(targetEntityScale, currentEntityScale + 0.025));
        }
    }


    /**
     * Entity shadows are a significant extra render pass on some mobile GPUs.
     * Disable them only in crowded local scenes, then restore the user's value.
     * If the user changes the option while optimization is active, their new
     * choice wins and is never overwritten.
     */
    private static void updateEntityShadows(Minecraft client, boolean crowdedScene) {
        if (client == null || client.options == null) return;

        if (BoosterConfig.smartEntityShadowOptimization && crowdedScene) {
            if (entityShadowOverrideSuppressed) return;

            boolean current = client.options.entityShadows().get();
            if (entityShadowsBeforeCrowd == null) {
                entityShadowsBeforeCrowd = current;
            } else if (lastAppliedEntityShadows != null
                    && current != lastAppliedEntityShadows) {
                // A manual user change while crowded disables this override
                // until the scene is no longer crowded.
                entityShadowOverrideSuppressed = true;
                entityShadowsBeforeCrowd = null;
                lastAppliedEntityShadows = null;
                return;
            }

            if (current) client.options.entityShadows().set(false);
            lastAppliedEntityShadows = false;
            return;
        }

        entityShadowOverrideSuppressed = false;
        restoreEntityShadows(client);
    }

    private static void restoreEntityShadows(Minecraft client) {
        entityShadowOverrideSuppressed = false;
        if (entityShadowsBeforeCrowd == null) return;
        if (client != null && client.options != null) {
            boolean current = client.options.entityShadows().get();
            if (lastAppliedEntityShadows == null || current == lastAppliedEntityShadows) {
                client.options.entityShadows().set(entityShadowsBeforeCrowd);
            }
        }
        entityShadowsBeforeCrowd = null;
        lastAppliedEntityShadows = null;
    }

    /**
     * Rendering-only culling for distant dropped items in dense loot piles.
     * Item entities remain in the world and keep their normal pickup/despawn
     * behavior; only their client-side renderer is skipped.
     */
    public static boolean shouldCullDroppedItem(ItemEntity item) {
        if (!BoosterConfig.smartDroppedItemCulling || lastDroppedItemCount < 32) return false;

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return false;

        // Never hide the exact item the player is looking at.
        if (client.hitResult instanceof EntityHitResult hit && hit.getEntity() == item) {
            return false;
        }

        double keepRadius = lastDroppedItemCount >= 64 ? 12.0 : 16.0;
        return item.distanceToSqr(client.player) > keepRadius * keepRadius;
    }

}
