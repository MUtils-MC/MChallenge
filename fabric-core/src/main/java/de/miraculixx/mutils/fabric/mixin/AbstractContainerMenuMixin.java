package de.miraculixx.mutils.fabric.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {
    @Shadow @Final public NonNullList<Slot> slots;
    @Shadow protected abstract boolean moveItemStackTo(ItemStack itemStack, int startSlot, int endSlot, boolean backwards);

    // Repeat slot fill until stack gone or inv full
    @Inject(method = "moveItemStackTo", at = @At("RETURN"))
    private void mutils$fillMore(ItemStack stack, int start, int end, boolean backwards, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || stack.isEmpty() || !limited(stack, start, end)) return;
        moveItemStackTo(stack, start, end, backwards);
    }

    private boolean limited(ItemStack stack, int start, int end) {
        for (int i = start; i < end && i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.container instanceof Inventory && slot.getMaxStackSize(stack) < stack.getMaxStackSize()) return true;
        }
        return false;
    }
}
