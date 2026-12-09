package de.miraculixx.mutils.fabric.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import de.miraculixx.mutils.fabric.client.render.HiddenBlocks;
import de.miraculixx.mutils.fabric.client.render.HiddenRegion;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The world copy vanilla builds chunk meshes from. Sodium has its own, see LevelSliceMixin */
@Mixin(RenderSectionRegion.class)
public abstract class RenderSectionRegionMixin implements BlockAndTintGetter, HiddenRegion {
    @Shadow @Final private int minSectionX;
    @Shadow @Final private int minSectionY;
    @Shadow @Final private int minSectionZ;
    @Shadow @Final private SectionCopy[] sections;
    @Shadow @Final private LevelLightEngine lightEngine;

    @ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
    private BlockState mutils$hide(BlockState state, @Local(argsOnly = true) BlockPos pos) {
        return HiddenBlocks.visible(state, pos.getX(), pos.getY(), pos.getZ());
    }

    @Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
    private void mutils$hideFluid(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
        if (HiddenBlocks.isActive()) cir.setReturnValue(getBlockState(pos).getFluidState());
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        if (HiddenBlocks.isActive()) return HiddenBlocks.light(this, layer, pos.getX(), pos.getY(), pos.getZ());
        return lightEngine.getLayerListener(layer).getLightValue(pos);
    }

    @Override
    public boolean mutils$inside(int x, int y, int z) {
        int sx = (x >> 4) - minSectionX, sy = (y >> 4) - minSectionY, sz = (z >> 4) - minSectionZ;
        return sx >= 0 && sy >= 0 && sz >= 0 && sx < RenderSectionRegion.SIZE && sy < RenderSectionRegion.SIZE && sz < RenderSectionRegion.SIZE;
    }

    @Override
    public BlockState mutils$state(int x, int y, int z) {
        if (!mutils$inside(x, y, z)) return Blocks.AIR.defaultBlockState();
        return sections[RenderSectionRegion.index(minSectionX, minSectionY, minSectionZ, x >> 4, y >> 4, z >> 4)].getBlockState(new BlockPos(x, y, z));
    }

    @Override
    public int mutils$light(LightLayer layer, int x, int y, int z) {
        return lightEngine.getLayerListener(layer).getLightValue(new BlockPos(x, y, z));
    }
}
