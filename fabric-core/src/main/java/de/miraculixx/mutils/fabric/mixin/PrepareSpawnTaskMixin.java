package de.miraculixx.mutils.fabric.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.miraculixx.mutils.fabric.event.MixinHooks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.config.PrepareSpawnTask;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PrepareSpawnTask.class)
public abstract class PrepareSpawnTaskMixin {
    @Shadow
    @Final
    MinecraftServer server;

    // The saved position of the player, read from its data
    @ModifyExpressionValue(method = "start", at = @At(value = "INVOKE", target = "Ljava/util/Optional;orElse(Ljava/lang/Object;)Ljava/lang/Object;", ordinal = 0))
    private Object mutils$gone(Object saved) {
        return MixinHooks.savedPosition(server, (ServerPlayer.SavedPosition) saved);
    }
}
