package de.blockspiel.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import net.minecraft.client.renderer.texture.TextureContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Roter Ladebildschirm: X - GAMES statt Mojang.
@Mixin(targets = "net.minecraft.client.gui.screens.LoadingOverlay$LogoTexture")
public class LogoMixin {
    @Inject(method = "loadContents", at = @At("RETURN"), require = 0)
    private void xgames(CallbackInfoReturnable<TextureContents> cir) {
        try (InputStream in = LogoMixin.class.getResourceAsStream("/assets/blockspiel/xgames.png")) {
            BufferedImage logo = ImageIO.read(in);
            NativeImage image = cir.getReturnValue().image();
            for (int x = 0; x < image.getWidth(); x++)
                for (int y = 0; y < image.getHeight(); y++)
                    image.setPixel(x, y, logo.getRGB(x * logo.getWidth() / image.getWidth(),
                            y * logo.getHeight() / image.getHeight()));
        } catch (Exception e) {
            e.printStackTrace();   // dann bleibt das normale Logo
        }
    }
}
