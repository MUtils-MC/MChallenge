package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.miraculixx.mutils.fabric.world.PassableBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Replaceable passable blocks take a placed block like air, on both sides */
@Mixin(BlockPlaceContext.class)
public abstract class BlockPlaceContextMixin {
    @ModifyReturnValue(method = "canPlace", at = @At("RETURN"))
    private boolean mutils$replace(boolean canPlace) {
        if (canPlace) return true;
        BlockPlaceContext self = (BlockPlaceContext) (Object) this;
        BlockPos pos = self.getClickedPos();
        return PassableBlocks.replaceable(self.getPlayer(), pos, self.getLevel().getBlockState(pos));
    }
}
