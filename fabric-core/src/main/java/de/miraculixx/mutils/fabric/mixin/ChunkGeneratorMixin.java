package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.world.TempWorlds;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("TAIL"))
    private void mutils$decorate(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        var shaper = TempWorlds.shaper((ChunkGenerator) (Object) this);
        if (shaper != null) shaper.decorate(level, chunk);
    }
}
