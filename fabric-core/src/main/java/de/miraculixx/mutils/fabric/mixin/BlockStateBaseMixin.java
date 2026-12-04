package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @ModifyReturnValue(method = "getDestroyProgress", at = @At("RETURN"))
    private float mutils$mining(float progress, Player player, BlockGetter level, BlockPos pos) {
        return MixinHooks.mining(player, pos, (BlockState) (Object) this, progress);
    }
}
