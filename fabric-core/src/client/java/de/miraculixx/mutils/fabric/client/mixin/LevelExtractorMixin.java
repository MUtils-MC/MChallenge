package de.miraculixx.mutils.fabric.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import de.miraculixx.mutils.fabric.world.PassableBlocks;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.util.Continuation;
import net.minecraft.world.level.blockscan.BlockStateConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Passable blocks do not cover the screen with their texture when the camera is inside them */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    @ModifyArg(method = "getViewBlockingState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/blockscan/BlockMatcher;forEachUntil(Lnet/minecraft/world/level/blockscan/BlockStateConsumer;)Z"))
    private static BlockStateConsumer mutils$passable(BlockStateConsumer consumer, @Local(argsOnly = true) LocalPlayer player) {
        return (pos, state) -> PassableBlocks.passable(player, pos, state) ? Continuation.CONTINUE : consumer.apply(pos, state);
    }
}
