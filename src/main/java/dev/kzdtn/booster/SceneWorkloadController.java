package dev.kzdtn.booster;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Applies temporary scene caps over BoosterEngine's desired settings.
 * This class does not own or cache a second baseline.
 */
public final class SceneWorkloadController {
    private static int tickCounter;
    private static String sceneSummary = "Scene: waiting for world";
    private static int lastEntityCount;
    private static int lastDistancePenalty;
    private static double lastEntityPenalty;

    private SceneWorkloadController() {}

    /** Re-evaluate immediately after a profile or adaptive target reset. */
    public static void reset() {
        tickCounter = 9;
    }

    public static String diagnostics(Minecraft client) {
        if (client == null || client.options == null) return sceneSummary;
        return sceneSummary
                + " | Entities " + lastEntityCount
                + " | RD " + client.options.renderDistance().get()
                + "/" + BoosterEngine.targetRenderDistance()
                + " | ED " + String.format(java.util.Locale.ROOT, "%.2f",
                    client.options.entityDistanceScaling().get())
                + " | Cap -" + lastDistancePenalty + "/-"
                + String.format(java.util.Locale.ROOT, "%.2f", lastEntityPenalty);
    }

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null || client.options == null) {
            sceneSummary = "Scene: no world";
            return;
        }

        // Scene classification is throttled; there is no per-frame entity scan.
        if (++tickCounter < 10) return;
        tickCounter = 0;

        boolean inventoryOrMenu = client.screen != null;
        boolean elytraTravel = client.player.isFallFlying();
        boolean lookingAtGround = client.player.getXRot() >= 55.0F;
        boolean targetingLivingEntity = client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity;

        int entityCount = client.level.getEntityCount();
        boolean crowdedScene = entityCount >= 80;
        boolean combatScene = targetingLivingEntity && entityCount >= 12;

        int distancePenalty = 0;
        double entityPenalty = 0.0;

        if (inventoryOrMenu) {
            distancePenalty = Math.max(distancePenalty, 1);
            entityPenalty = Math.max(entityPenalty, 0.10);
        }
        if (crowdedScene) entityPenalty = Math.max(entityPenalty, 0.20);
        if (combatScene) entityPenalty = Math.max(entityPenalty, 0.15);
        if (elytraTravel) {
            distancePenalty = Math.max(distancePenalty, 2);
            entityPenalty = Math.max(entityPenalty, 0.10);
        }
        if (lookingAtGround) distancePenalty = Math.max(distancePenalty, 1);

        lastEntityCount = entityCount;
        lastDistancePenalty = distancePenalty;
        lastEntityPenalty = entityPenalty;
        sceneSummary = "Scene: "
                + (inventoryOrMenu ? "GUI " : "")
                + (crowdedScene ? "CROWD " : "")
                + (combatScene ? "COMBAT " : "")
                + (elytraTravel ? "ELYTRA " : "")
                + (lookingAtGround ? "GROUND" : "");
        if (sceneSummary.equals("Scene: ")) sceneSummary = "Scene: NORMAL";

        int targetDistance = Math.max(2, BoosterEngine.targetRenderDistance() - distancePenalty);
        double targetEntityScale = Math.max(0.20,
                BoosterEngine.targetEntityScale() - entityPenalty);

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
