package dev.kzdtn.booster.mixin;

import dev.kzdtn.booster.SceneWorkloadController;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Skips only the client render pass for distant dropped items when the nearby
 * loot count is high. It does not remove entities or alter game simulation.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void kzmb$cullDistantDroppedItems(
            E entity,
            Frustum frustum,
            double cameraX,
            double cameraY,
            double cameraZ,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (entity instanceof ItemEntity item
                && SceneWorkloadController.shouldCullDroppedItem(item)) {
            cir.setReturnValue(false);
        }
    }
}
