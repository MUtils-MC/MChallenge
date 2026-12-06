package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Inventory.class)
public abstract class InventoryMixin implements Container {
    @Shadow @Final public Player player;

    @Override
    public int getMaxStackSize() {
        return MixinHooks.stackLimit(player, Container.super.getMaxStackSize());
    }

    @WrapOperation(method = "placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I"))
    private int mutils$placeBack(ItemStack item, Operation<Integer> original) {
        return Math.min(original.call(item), getMaxStackSize());
    }
}
