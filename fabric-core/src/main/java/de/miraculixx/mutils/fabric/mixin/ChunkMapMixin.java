package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.world.TempWorlds;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
    @Shadow
    @Final
    ServerLevel level;

    @Inject(method = "saveAllChunks", at = @At("HEAD"), cancellable = true)
    private void mutils$skipDeleted(boolean flush, CallbackInfo ci) {
        if (TempWorlds.isClosing(level.dimension())) ci.cancel();
    }
}
