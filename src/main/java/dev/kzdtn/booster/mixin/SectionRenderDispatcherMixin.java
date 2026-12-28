package dev.kzdtn.booster.mixin;

import dev.kzdtn.booster.ChunkUploadMonitor;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Measures render-thread CPU time spent submitting pending chunk uploads. */
@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherMixin {
    @Inject(method = "uploadAllPendingUploads", at = @At("HEAD"))
    private void kzmb$beginChunkUploadTiming(CallbackInfo ci) {
        ChunkUploadMonitor.begin();
    }

    @Inject(method = "uploadAllPendingUploads", at = @At("RETURN"))
    private void kzmb$endChunkUploadTiming(CallbackInfo ci) {
        ChunkUploadMonitor.end();
    }
}
