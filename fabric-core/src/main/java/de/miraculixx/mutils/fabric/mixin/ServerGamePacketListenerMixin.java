package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.event.MixinHooks;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerMixin {
    @Shadow public ServerPlayer player;
    @Shadow public abstract void teleport(double x, double y, double z, float yRot, float xRot);

    @Inject(method = "handlePlayerPositionChange", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getBoundingBox()Lnet/minecraft/world/phys/AABB;", ordinal = 0))
    private void mutils$move(double x, double y, double z, float yRot, float xRot, boolean onGround, boolean collision, CallbackInfo ci) {
        if (!MixinHooks.move(player, new Vec3(x, y, z))) return;
        teleport(player.getX(), player.getY(), player.getZ(), yRot, xRot);
        ci.cancel();
    }

    @Inject(method = "handlePlayerAction", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"))
    private void mutils$swapHands(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (packet.getAction() != ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND || player.isSpectator()) return;
        if (!MixinHooks.swapHands(player)) return;
        player.containerMenu.sendAllDataToRemote();
        ci.cancel();
    }

    @Inject(method = "handleSetCarriedItem", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getInventory()Lnet/minecraft/world/entity/player/Inventory;", ordinal = 0))
    private void mutils$selectSlot(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
        if (!MixinHooks.selectSlot(player, packet.getSlot())) return;
        player.connection.send(new ClientboundSetHeldSlotPacket(player.getInventory().getSelectedSlot()));
        ci.cancel();
    }

    @Inject(method = "handleContainerClick", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;suppressRemoteUpdates()V"))
    private void mutils$click(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        if (!MixinHooks.click(player, packet.slotNum(), packet.buttonNum(), packet.containerInput())) return;
        player.containerMenu.sendAllDataToRemote();
        ci.cancel();
    }

    @Inject(method = "handlePlayerInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;setShiftKeyDown(Z)V"))
    private void mutils$sneak(ServerboundPlayerInputPacket packet, CallbackInfo ci) {
        MixinHooks.sneak(player, packet.input().shift());
    }

    @ModifyReturnValue(method = "getMaximumFlyingTicks", at = @At("RETURN"))
    private int mutils$floating(int ticks, Entity entity) {
        return MixinHooks.floating(player) ? Integer.MAX_VALUE : ticks;
    }
}
