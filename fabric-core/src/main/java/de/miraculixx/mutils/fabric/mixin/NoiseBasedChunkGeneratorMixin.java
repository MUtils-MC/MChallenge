package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.miraculixx.mutils.fabric.world.TempWorlds;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CompletableFuture;

@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
    @ModifyReturnValue(method = "buildTerrain(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/server/level/WorldGenRegion;Ljava/util/Set;)Ljava/util/concurrent/CompletableFuture;",
        at = @At("RETURN"))
    private CompletableFuture<ChunkAccess> mutils$terrain(CompletableFuture<ChunkAccess> future) {
        var shaper = TempWorlds.shaper((ChunkGenerator) (Object) this);
        if (shaper == null) return future;
        return future.thenApply(chunk -> {
            shaper.terrain(chunk);
            return chunk;
        });
    }
}
