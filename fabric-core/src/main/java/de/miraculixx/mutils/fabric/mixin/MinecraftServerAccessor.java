package de.miraculixx.mutils.fabric.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.concurrent.Executor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("levels")
    Map<ResourceKey<Level>, ServerLevel> mutils$levels();

    @Mutable
    @Accessor("levels")
    void mutils$setLevels(Map<ResourceKey<Level>, ServerLevel> levels);

    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess mutils$storage();

    @Accessor("executor")
    Executor mutils$executor();
}
