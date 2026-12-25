package de.miraculixx.mutils.fabric.mixin;

import net.minecraft.world.level.dimension.end.EnderDragonFight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EnderDragonFight.class)
public interface EnderDragonFightAccessor {
    @Accessor("dragonKilled")
    boolean mutils$dragonKilled();

    @Accessor("dragonKilled")
    void mutils$setDragonKilled(boolean killed);

    @Invoker("spawnExitPortal")
    void mutils$spawnExitPortal(boolean activated);
}
