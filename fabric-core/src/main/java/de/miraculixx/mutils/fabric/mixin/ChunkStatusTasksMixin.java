package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.world.TempWorlds;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(ChunkStatusTasks.class)
public abstract class ChunkStatusTasksMixin {
    // Light needs the neighbors past their features, so no feature writes into this chunk anymore
    @Inject(method = "light", at = @At("HEAD"))
    private static void mutils$finish(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk,
                                      CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        TempWorlds.finish(context.generator(), chunk);
    }
}
