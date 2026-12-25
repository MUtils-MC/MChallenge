package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.google.common.collect.ImmutableList;
import de.miraculixx.mutils.fabric.world.EntityCages;
import de.miraculixx.mutils.fabric.world.EntityGravity;
import de.miraculixx.mutils.fabric.world.PassableBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @ModifyReturnValue(method = "collectCollidersIgnoringWorldBorder(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Ljava/util/List;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;", at = @At("RETURN"))
    private static List<VoxelShape> mutils$cage(List<VoxelShape> colliders, Entity source, Level level, List<VoxelShape> entityColliders, AABB box) {
        VoxelShape cage = EntityCages.shape(source);
        if (cage == null) return colliders;
        return ImmutableList.<VoxelShape>builderWithExpectedSize(colliders.size() + 1).addAll(colliders).add(cage).build();
    }

    @ModifyReturnValue(method = "getGravity", at = @At("RETURN"))
    private double mutils$gravity(double gravity) {
        return EntityGravity.gravity((Entity) (Object) this, gravity);
    }

    // Vanilla checks the blocks directly, without collisions. Same check, without passable blocks
    @ModifyReturnValue(method = "isInWall", at = @At("RETURN"))
    private boolean mutils$passableWall(boolean inWall) {
        Entity self = (Entity) (Object) this;
        if (!inWall || !PassableBlocks.hasRules(self)) return inWall;
        float width = self.getBbWidth() * 0.8F;
        AABB eyes = AABB.ofSize(self.getEyePosition(), width, 1.0E-6, width);
        return BlockPos.betweenClosedStream(eyes).anyMatch(pos -> {
            BlockState state = self.level().getBlockState(pos);
            return !state.isAir() && state.isSuffocating(self.level(), pos) && !PassableBlocks.passable(self, pos, state)
                && Shapes.joinIsNotEmpty(state.getCollisionShape(self.level(), pos).move(pos), Shapes.create(eyes), BooleanOp.AND);
        });
    }
}
