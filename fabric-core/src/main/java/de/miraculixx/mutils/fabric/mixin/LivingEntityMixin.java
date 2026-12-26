package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import de.miraculixx.mutils.fabric.world.EntityGravity;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.storage.loot.LootTable;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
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

    // Water takes away most of the gravity
    @Inject(method = "travelInFluid", at = @At("TAIL"))
    private void mutils$fluidPush(CallbackInfo ci) {
        EntityGravity.fluidPush((LivingEntity) (Object) this);
    }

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

    @ModifyVariable(method = {"heal", "healNaturally"}, at = @At("HEAD"), argsOnly = true)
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

    @ModifyReturnValue(method = "canGlide", at = @At("RETURN"))
    private boolean mutils$glide(boolean glide) {
        return glide || MixinHooks.glide((LivingEntity) (Object) this);
    }

    // Gliding without an elytra has nothing to damage
    @WrapOperation(method = "updateFallFlying", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;getRandom(Ljava/util/List;Lnet/minecraft/util/RandomSource;)Ljava/lang/Object;"))
    private Object mutils$glider(List<?> slots, RandomSource random, Operation<Object> original) {
        return slots.isEmpty() ? EquipmentSlot.BODY : original.call(slots, random);
    }

    @ModifyExpressionValue(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getLootTable()Ljava/util/Optional;"))
    private Optional<ResourceKey<LootTable>> mutils$loot(Optional<ResourceKey<LootTable>> table) {
        return MixinHooks.entityLoot((LivingEntity) (Object) this, table);
    }

    @ModifyExpressionValue(method = "dropExperience", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;getExperienceReward(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;)I"))
    private int mutils$experience(int amount, @Local(argsOnly = true) Entity killer) {
        return MixinHooks.experience((LivingEntity) (Object) this, killer, amount);
    }

    @Inject(method = "onEffectAdded", at = @At("TAIL"))
    private void mutils$effectAdded(MobEffectInstance effect, Entity source, CallbackInfo ci) {
        MixinHooks.effect((LivingEntity) (Object) this, effect, false);
    }

    @Inject(method = "onEffectUpdated", at = @At("TAIL"))
    private void mutils$effectUpdated(MobEffectInstance effect, boolean refresh, Entity source, CallbackInfo ci) {
        MixinHooks.effect((LivingEntity) (Object) this, effect, false);
    }

    @Inject(method = "onEffectsRemoved", at = @At("TAIL"))
    private void mutils$effectsRemoved(Collection<MobEffectInstance> effects, CallbackInfo ci) {
        effects.forEach(effect -> MixinHooks.effect((LivingEntity) (Object) this, effect, true));
    }
}
