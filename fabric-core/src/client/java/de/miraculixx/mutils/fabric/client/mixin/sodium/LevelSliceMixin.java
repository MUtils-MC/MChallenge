package de.miraculixx.mutils.fabric.client.mixin.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks;
import de.miraculixx.mutils.fabric.client.render.HiddenRegion;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.caffeinemc.mods.sodium.client.world.PalettedContainerROExtension;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sodium's world copy for chunk meshes. Its own occlusion culling also reads from here, so hidden blocks never count as solid */
@Mixin(LevelSlice.class)
public abstract class LevelSliceMixin implements HiddenRegion {
    @Shadow @Final private BlockState[][] blockArrays;
    @Shadow @Final private DataLayer[][] lightArrays;
    @Shadow private int originBlockX;
    @Shadow private int originBlockY;
    @Shadow private int originBlockZ;

    @ModifyReturnValue(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
    private BlockState mutils$hide(BlockState state, @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true, ordinal = 2) int z) {
        return HiddenBlocks.visible(state, x, y, z);
    }

    @Inject(method = "getBrightness", at = @At("HEAD"), cancellable = true)
    private void mutils$light(LightLayer layer, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (HiddenBlocks.isActive() && mutils$inside(pos.getX(), pos.getY(), pos.getZ()))
            cir.setReturnValue(HiddenBlocks.light(this, layer, pos.getX(), pos.getY(), pos.getZ()));
    }

    // Sodium only copies the blocks 2 around the section, the light guess needs the full neighbor sections
    @SuppressWarnings({"rawtypes", "unchecked"})
    @WrapOperation(method = "unpackBlockData", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/world/PalettedContainerROExtension;sodium$unpack([Ljava/lang/Object;IIIIII)V"))
    private void mutils$unpackAll(PalettedContainerROExtension container, Object[] blocks, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Operation<Void> unpack) {
        if (HiddenBlocks.isActive()) container.sodium$unpack(blocks);
        else unpack.call(container, blocks, minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    public boolean mutils$inside(int x, int y, int z) {
        int rx = x - originBlockX, ry = y - originBlockY, rz = z - originBlockZ;
        return rx >= 0 && ry >= 0 && rz >= 0 && rx < 48 && ry < 48 && rz < 48;
    }

    @Override
    public BlockState mutils$state(int x, int y, int z) {
        if (!mutils$inside(x, y, z)) return Blocks.AIR.defaultBlockState();
        int rx = x - originBlockX, ry = y - originBlockY, rz = z - originBlockZ;
        return blockArrays[LevelSlice.getLocalSectionIndex(rx >> 4, ry >> 4, rz >> 4)][LevelSlice.getLocalBlockIndex(rx & 15, ry & 15, rz & 15)];
    }

    @Override
    public int mutils$light(LightLayer layer, int x, int y, int z) {
        if (!mutils$inside(x, y, z)) return 0;
        int rx = x - originBlockX, ry = y - originBlockY, rz = z - originBlockZ;
        DataLayer light = lightArrays[LevelSlice.getLocalSectionIndex(rx >> 4, ry >> 4, rz >> 4)][layer.ordinal()];
        return light == null ? 0 : light.get(rx & 15, ry & 15, rz & 15);
    }
}
