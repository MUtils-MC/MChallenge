package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.AdminCheck;
import de.miraculixx.mutils.fabric.event.MixinHooks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @ModifyReturnValue(method = "permissions", at = @At("RETURN"))
    private PermissionSet mutils$host(PermissionSet permissions) {
        var self = (ServerPlayer) (Object) this;
        return self.level().getServer().isSingleplayerOwner(self.nameAndId()) ? AdminCheck.withHost(permissions) : permissions;
    }

    @ModifyReturnValue(method = "broadcastToPlayer", at = @At("RETURN"))
    private boolean mutils$hide(boolean visible) {
        return visible && !MixinHooks.isHidden((ServerPlayer) (Object) this);
    }

    @Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;", at = @At("HEAD"), cancellable = true)
    private void mutils$teleport(TeleportTransition transition, CallbackInfoReturnable<ServerPlayer> cir) {
        var self = (ServerPlayer) (Object) this;
        if (!self.isRemoved() && MixinHooks.teleport(self, transition.newLevel(), transition.position())) cir.setReturnValue(null);
    }

    @WrapOperation(method = "findRespawnPositionAndUseSpawnBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel mutils$respawnPoint(MinecraftServer server, ResourceKey<Level> key, Operation<ServerLevel> original) {
        return MixinHooks.respawnPoint(original.call(server, key));
    }

    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;", at = @At("HEAD"), cancellable = true)
    private void mutils$drop(ItemStack item, boolean thrown, net.minecraft.util.Prediction prediction, CallbackInfoReturnable<ItemEntity> cir) {
        var self = (ServerPlayer) (Object) this;
        if (!thrown || !MixinHooks.drop(self, item)) return;
        self.getInventory().add(item);
        self.containerMenu.sendAllDataToRemote();
        // What does not fit back into the inventory has to drop
        if (item.isEmpty()) cir.setReturnValue(null);
    }
}
