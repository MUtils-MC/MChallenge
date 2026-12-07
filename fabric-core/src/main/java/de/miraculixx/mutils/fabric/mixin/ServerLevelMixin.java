package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.miraculixx.mutils.fabric.event.MixinHooks;
import de.miraculixx.mutils.fabric.world.TempWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    // Temporary worlds have their own seed
    @ModifyReturnValue(method = "getSeed", at = @At("RETURN"))
    private long mutils$seed(long seed) {
        return TempWorlds.seed(((ServerLevel) (Object) this).dimension(), seed);
    }

    @ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/WorldOptions;seed()J"))
    private long mutils$structureSeed(long seed) {
        return TempWorlds.seed(((ServerLevel) (Object) this).dimension(), seed);
    }

    @ModifyReturnValue(method = "canSpreadFireAround", at = @At("RETURN"))
    private boolean mutils$fireSpread(boolean spread, BlockPos pos) {
        return spread && !MixinHooks.fireSpread((ServerLevel) (Object) this, pos);
    }

    @Inject(method = {"addFreshEntity", "addWithUUID"}, at = @At("HEAD"), cancellable = true)
    private void mutils$spawn(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity.isRemoved()) return;
        Boolean result = MixinHooks.spawn((ServerLevel) (Object) this, entity);
        if (result != null) cir.setReturnValue(result);
    }
}
