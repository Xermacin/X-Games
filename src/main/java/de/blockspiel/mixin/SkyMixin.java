package de.blockspiel.mixin;

import de.blockspiel.Blockspiel;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Blockvoid: roter Himmel mit Sternen, kein Nebel, keine Wolken.
@Mixin(EnvironmentAttributeProbe.class)
public class SkyMixin {
    @Inject(method = "getValue", at = @At("HEAD"), cancellable = true, require = 0)
    private void blockvoid(EnvironmentAttribute<?> attribute, float partialTicks,
                           CallbackInfoReturnable<Object> cir) {
        if (!Blockspiel.voidActive) return;
        if (attribute == EnvironmentAttributes.SKY_COLOR || attribute == EnvironmentAttributes.FOG_COLOR) {
            cir.setReturnValue(Integer.valueOf(0xFF8B0000));
        } else if (attribute == EnvironmentAttributes.SUNRISE_SUNSET_COLOR
                || attribute == EnvironmentAttributes.CLOUD_COLOR) {
            cir.setReturnValue(Integer.valueOf(0));
        } else if (attribute == EnvironmentAttributes.STAR_BRIGHTNESS) {
            cir.setReturnValue(Float.valueOf(1.0F));
        } else if (attribute == EnvironmentAttributes.FOG_START_DISTANCE) {
            cir.setReturnValue(Float.valueOf(10000.0F));
        } else if (attribute == EnvironmentAttributes.FOG_END_DISTANCE
                || attribute == EnvironmentAttributes.SKY_FOG_END_DISTANCE) {
            cir.setReturnValue(Float.valueOf(20000.0F));
        }
    }
}
