package de.miraculixx.mutils.fabric.client.mixin;

import de.miraculixx.mutils.fabric.client.render.EntityMarks;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void mutils$label(T entity, S state, float partialTicks, CallbackInfo ci) {
        EntityMarks.extract(entity, state, partialTicks);
    }
}
