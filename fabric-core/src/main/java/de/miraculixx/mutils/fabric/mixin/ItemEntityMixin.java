package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean mutils$pickup(Inventory inventory, ItemStack item, Operation<Boolean> add, @Local(argsOnly = true) Player player) {
        if (player instanceof ServerPlayer p && MixinHooks.pickup(p, (ItemEntity) (Object) this)) return false;
        return add.call(inventory, item);
    }

    @Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
    private void mutils$merge(ItemEntity other, CallbackInfo ci) {
        if (MixinHooks.merge((ItemEntity) (Object) this, other)) ci.cancel();
    }
}
