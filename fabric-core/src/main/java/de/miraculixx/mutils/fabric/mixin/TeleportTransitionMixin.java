package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.miraculixx.mutils.fabric.event.MixinHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TeleportTransition.class)
public abstract class TeleportTransitionMixin {
    @ModifyExpressionValue(method = {"createDefault", "missingRespawnBlock"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;findRespawnDimension()Lnet/minecraft/server/level/ServerLevel;"))
    private static ServerLevel mutils$respawnLevel(ServerLevel level) {
        return MixinHooks.respawnLevel(level);
    }
}
