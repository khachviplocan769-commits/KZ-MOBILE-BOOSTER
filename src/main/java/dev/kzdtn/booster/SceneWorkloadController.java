package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Applies short-lived, reversible visual-workload caps for expensive client scenes.
 *
 * This is deliberately a settings-level governor, not a renderer replacement.
 * It never removes entities, changes hitboxes, or alters server simulation.
 */
public final class SceneWorkloadController {
    private static int baseRenderDistance = -1;
    private static double baseEntityScale = -1.0;
    private static int tickCounter;

    private SceneWorkloadController() {}

    /** Call after a profile is applied so the profile remains the recovery baseline. */
    public static void resetBaseline(Minecraft client) {
        if (client == null || client.options == null) return;
        baseRenderDistance = client.options.renderDistance().get();
        baseEntityScale = client.options.entityDistanceScaling().get();
        tickCounter = 0;
    }

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null || client.options == null) {
            return;
        }
        if (baseRenderDistance < 0 || baseEntityScale < 0.0) resetBaseline(client);

        // Scene classification is intentionally throttled; no per-frame entity scans.
        if (++tickCounter < 10) return;
        tickCounter = 0;

        boolean inventoryOrMenu = client.screen != null;
        boolean elytraTravel = client.player.isFallFlying();
        boolean lookingAtGround = client.player.getXRot() >= 55.0F;
        boolean targetingLivingEntity = client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity;

        // ClientLevel exposes this count directly, avoiding an allocation or entity iteration.
        int entityCount = client.level.getEntityCount();
        boolean crowdedScene = entityCount >= 80;
        boolean combatScene = targetingLivingEntity && entityCount >= 12;

        int distancePenalty = 0;
        double entityPenalty = 0.0;

        if (inventoryOrMenu) {
            // Keep the world behind the GUI cheaper; the GUI itself is not modified.
            distancePenalty = Math.max(distancePenalty, 1);
            entityPenalty = Math.max(entityPenalty, 0.10);
        }
        if (crowdedScene) entityPenalty = Math.max(entityPenalty, 0.20);
        if (combatScene) entityPenalty = Math.max(entityPenalty, 0.15);
        if (elytraTravel) {
            // Reduce local render workload while the client is moving through chunks quickly.
            distancePenalty = Math.max(distancePenalty, 2);
            entityPenalty = Math.max(entityPenalty, 0.10);
        }
        if (lookingAtGround) {
            // Conservative fallback for the reported terrain-heavy camera angle.
            distancePenalty = Math.max(distancePenalty, 1);
        }

        int targetDistance = Math.max(2, baseRenderDistance - distancePenalty);
        double targetEntityScale = Math.max(0.20, baseEntityScale - entityPenalty);

        // Apply reductions immediately, but restore one step at a time to avoid oscillation.
        int currentDistance = client.options.renderDistance().get();
        if (currentDistance > targetDistance) {
            client.options.renderDistance().set(targetDistance);
        } else if (currentDistance < targetDistance) {
            client.options.renderDistance().set(Math.min(targetDistance, currentDistance + 1));
        }

        double currentEntityScale = client.options.entityDistanceScaling().get();
        if (currentEntityScale > targetEntityScale) {
            client.options.entityDistanceScaling().set(targetEntityScale);
        } else if (currentEntityScale < targetEntityScale) {
            client.options.entityDistanceScaling().set(
                    Math.min(targetEntityScale, currentEntityScale + 0.025));
        }
    }
}
