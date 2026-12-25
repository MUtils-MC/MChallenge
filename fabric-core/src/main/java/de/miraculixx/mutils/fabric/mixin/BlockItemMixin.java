package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "place", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private void mutils$place(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir,
                              @Local(ordinal = 1) BlockPlaceContext placing, @Local BlockState state) {
        if (!(placing.getPlayer() instanceof ServerPlayer player)) return;
        if (!MixinHooks.place(player, placing.getClickedPos(), state, placing.getItemInHand())) return;
        player.containerMenu.sendAllDataToRemote();
        cir.setReturnValue(InteractionResult.FAIL);
    }
}
