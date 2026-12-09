package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.miraculixx.mutils.fabric.world.FakeBlocks;
import de.miraculixx.mutils.fabric.world.PassableBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Aiming goes through passable blocks and hits fake blocks */
@Mixin(ClipContext.class)
public abstract class ClipContextMixin {
    @Shadow @Final private CollisionContext collisionContext;
    @Shadow @Final private ClipContext.Block block;

    @ModifyReturnValue(method = "getBlockShape", at = @At("RETURN"))
    private VoxelShape mutils$passable(VoxelShape shape, @Local(argsOnly = true) BlockState state, @Local(argsOnly = true) BlockGetter level, @Local(argsOnly = true) BlockPos pos) {
        if (!(collisionContext instanceof EntityCollisionContext entity)) return shape;
        BlockState seen = FakeBlocks.view(entity.getEntity(), pos, state);
        if (PassableBlocks.passable(entity.getEntity(), pos, seen)) return Shapes.empty();
        return seen == state ? shape : block.get(seen, level, pos, collisionContext);
    }
}
