package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.miraculixx.mutils.fabric.event.MixinHooks;
import de.miraculixx.mutils.fabric.world.TempWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalBlockMixin {
    @WrapOperation(method = "getPortalDestination", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel mutils$target(MinecraftServer server, ResourceKey<Level> key, Operation<ServerLevel> original, ServerLevel from, Entity entity, BlockPos pos) {
        return MixinHooks.portalLevel(from, original.call(server, key), false);
    }

    // Vanilla compares with the key of the nether, temporary worlds have their own
    @ModifyVariable(method = "getPortalDestination", at = @At("STORE"), ordinal = 0)
    private boolean mutils$toNether(boolean toNether, ServerLevel from) {
        return !TempWorlds.isNether(from);
    }

    @ModifyReturnValue(method = "getPortalDestination", at = @At("RETURN"))
    private TeleportTransition mutils$portal(TeleportTransition transition, ServerLevel from, Entity entity, BlockPos pos) {
        return MixinHooks.portal(entity, from, transition);
    }
}
