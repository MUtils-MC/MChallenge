package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = {"addFreshEntity", "addWithUUID"}, at = @At("HEAD"), cancellable = true)
    private void mutils$spawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity.isRemoved()) return;
        Boolean result = MixinHooks.spawn((ServerLevel) (Object) this, entity);
        if (result != null) cir.setReturnValue(result);
    }
}
