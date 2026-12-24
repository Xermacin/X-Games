package de.blockspiel.mixin;

import de.blockspiel.Blockspiel;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Blockvoid: schwarzer Himmel ohne Sterne, nur Lichtquellen machen hell.
@Mixin(EnvironmentAttributeProbe.class)
public class SkyMixin {
    @Inject(method = "getValue", at = @At("RETURN"), cancellable = true, require = 0)
    private void blockvoid(EnvironmentAttribute<?> attribute, float partialTicks,
                           CallbackInfoReturnable<Object> cir) {
        if (!Blockspiel.voidActive) return;
        // Nur ersetzen, wenn der Typ passt, sonst stürzt das Spiel ab.
        Object old = cir.getReturnValue();
        if (attribute == EnvironmentAttributes.SKY_COLOR || attribute == EnvironmentAttributes.FOG_COLOR) {
            if (old instanceof Vector3fc) cir.setReturnValue(new Vector3f(0.0F, 0.0F, 0.0F));
            else if (old instanceof Vector4fc) cir.setReturnValue(new Vector4f(0.0F, 0.0F, 0.0F, 1.0F));
            else if (old instanceof Integer) cir.setReturnValue(Integer.valueOf(0xFF000000));
        } else if (attribute == EnvironmentAttributes.SUNRISE_SUNSET_COLOR
                || attribute == EnvironmentAttributes.CLOUD_COLOR) {
            // Unsichtbar geht nur, wenn die Farbe eine Durchsichtigkeit hat.
            if (old instanceof Vector4fc) cir.setReturnValue(new Vector4f(0.0F, 0.0F, 0.0F, 0.0F));
            else if (old instanceof Integer) cir.setReturnValue(Integer.valueOf(0));
        } else if (old instanceof Float) {
            if (attribute == EnvironmentAttributes.STAR_BRIGHTNESS) {
                cir.setReturnValue(Float.valueOf(0.0F));
            } else if (attribute == EnvironmentAttributes.SKY_LIGHT_FACTOR) {
                cir.setReturnValue(Float.valueOf(0.0F));
            } else if (attribute == EnvironmentAttributes.FOG_START_DISTANCE) {
                cir.setReturnValue(Float.valueOf(10000.0F));
            } else if (attribute == EnvironmentAttributes.FOG_END_DISTANCE
                    || attribute == EnvironmentAttributes.SKY_FOG_END_DISTANCE) {
                cir.setReturnValue(Float.valueOf(20000.0F));
            }
        }
    }
}
