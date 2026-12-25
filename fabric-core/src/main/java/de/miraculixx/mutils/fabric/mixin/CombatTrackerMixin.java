package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CombatTracker.class)
public abstract class CombatTrackerMixin {
    @Shadow @Final private LivingEntity mob;

    @ModifyReturnValue(method = "getDeathMessage", at = @At("RETURN"))
    private Component mutils$deathMessage(Component message) {
        return MixinHooks.deathMessage(mob, message);
    }
}
