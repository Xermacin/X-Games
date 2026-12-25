package de.blockspiel;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

// Markiert die Mob-Texturen für den Shader und malt die Augen aufs Gesicht.
// Deckkraft 253 = Mob (wird schwarz), 252 = leuchtendes Auge.
final class MobSkins {
    private static final Set<String> NO_MOBS = Set.of("player", "equipment", "boat", "chest_boat", "chest",
            "banner", "shield", "decorated_pot", "bell", "conduit", "enchantment", "end_portal", "beacon",
            "experience", "fishing", "trident", "armorstand", "minecart", "projectiles", "lead_knot",
            "cushion", "end_crystal");

    static void write(Minecraft client, Path root) throws IOException {
        var textures = client.getResourceManager()
                .listResources("textures/entity", i -> i.getPath().endsWith(".png")).keySet();
        for (Identifier id : textures) {
            if (!id.getNamespace().equals("minecraft")) continue;
            String path = id.getPath().substring("textures/entity/".length());
            if (NO_MOBS.contains(path.split("/")[0])) continue;
            BufferedImage source;
            try (InputStream in = client.getResourceManager().getResourceStack(id).get(0).open()) {
                source = ImageIO.read(in);
            }
            if (source == null) continue;
            int width = source.getWidth();
            int height = source.getHeight();
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            boolean eyeLayer = path.contains("_eyes");
            for (int x = 0; x < width; x++)
                for (int y = 0; y < height; y++) {
                    int argb = source.getRGB(x, y);
                    int alpha = argb >>> 24;
                    boolean lit = ((argb >> 16 & 255) + (argb >> 8 & 255) + (argb & 255)) > 60;
                    if (eyeLayer && alpha > 100 && lit) argb = 0xFCFFFFFF;
                    else if (alpha == 255) argb = 0xFD000000 | argb & 0xFFFFFF;
                    image.setRGB(x, y, argb);
                }
            paintEyes(image, path);
            Path file = root.resolve("assets/minecraft/" + id.getPath());
            Files.createDirectories(file.getParent());
            ImageIO.write(image, "png", file.toFile());
        }
    }

    // Vorderseite des Kopfes in der Textur: links, oben, Breite, Höhe.
    private static int[] face(String path) {
        if (path.contains("baby") || path.contains("/profession") || path.contains("/type/")) return null;
        if (path.matches("(zombie/(zombie|husk|drowned)|skeleton/(skeleton|stray|wither_skeleton|bogged|parched)"
                + "|creeper/creeper|pig/pig_[a-z]+)\\.png")) return new int[] {8, 8, 8, 8};
        if (path.startsWith("cow/")) return new int[] {6, 6, 8, 8};
        if (path.equals("sheep/sheep.png")) return new int[] {8, 8, 6, 6};
        if (path.startsWith("chicken/")) return new int[] {3, 3, 4, 6};
        if (path.matches("(villager/villager|zombie_villager/zombie_villager|wandering_trader/wandering_trader"
                + "|witch/witch|illager/(vindicator|pillager|evoker|illusioner)|iron_golem/iron_golem)\\.png"))
            return new int[] {8, 8, 8, 10};
        if (path.startsWith("piglin/")) return new int[] {8, 8, 10, 8};
        if (path.startsWith("wolf/") && !path.contains("armor") && !path.contains("collar"))
            return new int[] {4, 4, 6, 6};
        return null;
    }

    private static void paintEyes(BufferedImage image, String path) {
        int[] face = face(path);
        if (face == null) return;
        int size = face[2] > 6 ? 2 : 1;
        int y = face[1] + face[3] / 2;
        for (int x = 0; x < size; x++) {
            set(image, face[0] + 1 + x, y);
            set(image, face[0] + face[2] - 1 - size + x, y);
        }
    }

    private static void set(BufferedImage image, int x, int y) {
        if (x < image.getWidth() && y < image.getHeight()) image.setRGB(x, y, 0xFCFFFFFF);
    }
}
