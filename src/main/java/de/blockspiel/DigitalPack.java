package de.blockspiel;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;

// Erzeugt für jede Dimension neue Mob-Häute.
final class DigitalPack {
    private static final String ID = "file/blockdigital";
    private static long seen;
    private static boolean broken;

    static void tick(Minecraft client) {
        if (broken) return;
        try {
            boolean wanted = client.player != null && Digital.inside;
            boolean active = client.getResourcePackRepository().getSelectedIds().contains(ID);
            if (wanted && (!active || seen != Digital.seed) && client.gui.screen() == null) {
                seen = Digital.seed;
                build(client);
                client.getResourcePackRepository().reload();
                client.getResourcePackRepository().addPack(ID);
                client.reloadResourcePacks();
            } else if (!wanted && active) {
                client.getResourcePackRepository().removePack(ID);
                client.reloadResourcePacks();
            }
        } catch (Exception e) {
            broken = true;
            e.printStackTrace();
        }
    }

    private static void build(Minecraft client) throws IOException {
        Path root = client.getResourcePackDirectory().resolve("blockdigital");
        Files.createDirectories(root);
        Files.writeString(root.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Blockdigital\",\"min_format\":65,\"max_format\":999}}");
        Random random = new Random(seen);
        float hue = random.nextFloat();
        // Alte Beton-Texturen aus der früheren Version wegräumen.
        for (String name : new String[] {"black", "green", "lime", "cyan", "blue", "white"}) {
            Path old = root.resolve("assets/minecraft/textures/block/" + name + "_concrete.png");
            Files.deleteIfExists(old);
            Files.deleteIfExists(old.resolveSibling(name + "_concrete.png.mcmeta"));
        }

        // Haut der Mobs.
        Path equipment = root.resolve("assets/blockspiel/equipment");
        Files.createDirectories(equipment);
        for (int kind = 0; kind < 3; kind++) {
            String name = "digi" + kind;
            Files.writeString(equipment.resolve(name + ".json"),
                    "{\"layers\":{\"humanoid\":[{\"texture\":\"blockspiel:" + name + "\"}],"
                            + "\"humanoid_leggings\":[{\"texture\":\"blockspiel:" + name + "\"}]}}");
            float own = hue + random.nextFloat();
            for (String layer : new String[] {"humanoid", "humanoid_leggings"}) {
                Path folder = root.resolve("assets/blockspiel/textures/entity/equipment/" + layer);
                Files.createDirectories(folder);
                BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
                for (int x = 0; x < 64; x++)
                    for (int y = 0; y < 32; y++) {
                        if (x >= 32 && y < 16 && x < 40) continue;
                        if (x >= 32 && y < 16 && x >= 56) continue;
                        float light = (x * 7 + y * 3 + kind * x * y) % (5 + kind * 2) == 0 ? 0.9F : 0.12F;
                        image.setRGB(x, y, java.awt.Color.HSBtoRGB(own, 0.9F, light));
                    }
                ImageIO.write(image, "png", folder.resolve(name + ".png").toFile());
            }
        }
    }
}
