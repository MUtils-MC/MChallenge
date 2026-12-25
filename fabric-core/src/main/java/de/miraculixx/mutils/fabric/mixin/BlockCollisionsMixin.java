package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.miraculixx.mutils.fabric.world.FakeBlocks;
import de.miraculixx.mutils.fabric.world.PassableBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Every block collision of entities, for movement and suffocation, on both sides */
@Mixin(BlockCollisions.class)
public abstract class BlockCollisionsMixin {
    @Shadow @Final private CollisionContext context;

    @WrapOperation(method = "computeNext", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState mutils$passable(BlockGetter getter, BlockPos pos, Operation<BlockState> original) {
        BlockState state = original.call(getter, pos);
        if (!(context instanceof EntityCollisionContext entity)) return state;
        state = FakeBlocks.view(entity.getEntity(), pos, state);
        return PassableBlocks.passable(entity.getEntity(), pos, state) ? Blocks.AIR.defaultBlockState() : state;
    }
}
