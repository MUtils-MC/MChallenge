package de.miraculixx.mutils.fabric.client.mixin;

import de.miraculixx.mutils.fabric.event.ClientRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.TickRateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game never ticks faster than normal on the client, unless {@link ClientRules#getFasterTicks()} allows it */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow
    public ClientLevel level;

    @Inject(method = "getTickTargetMillis", at = @At("HEAD"), cancellable = true)
    private void mutils$fasterTicks(float defaultTickTargetMillis, CallbackInfoReturnable<Float> cir) {
        if (!ClientRules.INSTANCE.getFasterTicks() || level == null) return;
        TickRateManager manager = level.tickRateManager();
        if (manager.runsNormally()) cir.setReturnValue(manager.millisecondsPerTick());
    }
}
