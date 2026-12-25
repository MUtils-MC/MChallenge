package de.miraculixx.mutils.fabric.mixin;

import de.miraculixx.mutils.fabric.world.EntityGravity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
public abstract class AbstractBoatMixin {
    // Boats float on their own, without the gravity of other entities
    @Inject(method = "floatBoat", at = @At("TAIL"))
    private void mutils$fluidPush(CallbackInfo ci) {
        AbstractBoat self = (AbstractBoat) (Object) this;
        if (self.isInWater()) EntityGravity.fluidPush(self);
    }
}
