package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow protected ItemStack useItem;
    @Shadow public abstract void stopUsingItem();

    // After the checks for invulnerability, before shields and armor
    @Inject(method = "hurtServer", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getUseItem()Lnet/minecraft/world/item/ItemStack;", ordinal = 0))
    private void mutils$damage(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir,
                               @Local(argsOnly = true) LocalFloatRef amount, @Local(ordinal = 1) LocalFloatRef original) {
        float changed = MixinHooks.damage((LivingEntity) (Object) this, source, amount.get());
        if (changed < 0) {
            cir.setReturnValue(false);
            return;
        }
        amount.set(changed);
        original.set(changed);
    }

    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
    private float mutils$heal(float amount) {
        return MixinHooks.heal((LivingEntity) (Object) this, amount);
    }

    @Inject(method = "completeUsingItem", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
    private void mutils$consume(CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer player) || !MixinHooks.consume(player, useItem)) return;
        stopUsingItem();
        player.containerMenu.sendAllDataToRemote();
        ci.cancel();
    }
}
