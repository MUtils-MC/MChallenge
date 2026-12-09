package de.miraculixx.mutils.fabric.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.miraculixx.mutils.fabric.client.render.EntityMarks;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
    private <E extends Entity> boolean mutils$hidden(boolean visible, E entity) {
        return visible && !EntityMarks.isHidden(entity);
    }
}
