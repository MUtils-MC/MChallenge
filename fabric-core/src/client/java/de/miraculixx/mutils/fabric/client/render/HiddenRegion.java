package de.miraculixx.mutils.fabric.client.render;

import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

/** The copy of the world a renderer builds one chunk section from, read without hiding anything */
public interface HiddenRegion {
    boolean mutils$inside(int x, int y, int z);

    BlockState mutils$state(int x, int y, int z);

    int mutils$light(LightLayer layer, int x, int y, int z);
}
