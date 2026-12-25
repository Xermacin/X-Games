package de.blockspiel;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;

// Erzeugt für jede Dimension neue Texturen: grüne (später andere) Nullen und Einsen, die fließen.
final class DigitalPack {
    private static final String ID = "file/blockdigital";
    private static final String[] GLYPHS = {"111101101101111", "010110010010111"};   // 0 und 1, 3 x 5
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
        Path blocks = root.resolve("assets/minecraft/textures/block");
        Files.createDirectories(blocks);
        Files.writeString(root.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Blockdigital\",\"min_format\":65,\"max_format\":999}}");
        // Die erste Dimension ist grün, danach bekommt jede eine eigene Farbe.
        Random random = new Random(seen);
        float hue = Math.floorMod(seen, 4L) == 0 ? 0.33F : random.nextFloat();
        rain(blocks, "black_concrete", hue, 0.45F, 0.02F, random);
        rain(blocks, "green_concrete", hue, 1.0F, 0.12F, random);
        rain(blocks, "lime_concrete", hue + 0.2F, 1.0F, 0.3F, random);
        rain(blocks, "cyan_concrete", hue + 0.45F, 1.0F, 0.3F, random);
        rain(blocks, "blue_concrete", hue + 0.7F, 1.0F, 0.3F, random);
        rain(blocks, "white_concrete", hue, 1.0F, 0.85F, random);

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

    // 16 Bilder untereinander; jedes ist um einen Pixel nach unten verschoben.
    private static void rain(Path folder, String name, float hue, float glyph, float back, Random random)
            throws IOException {
        int[][] tile = new int[16][16];
        for (int column = 0; column < 4; column++) {
            int shift = random.nextInt(16);
            int[] digit = {random.nextInt(2), random.nextInt(2)};
            for (int y = 0; y < 16; y++) {
                float fade = 0.25F + 0.75F * ((y + shift) % 16) / 15.0F;   // Verlauf
                for (int x = 0; x < 4; x++) {
                    int row = y % 8;
                    boolean on = x < 3 && row < 5 && GLYPHS[digit[y / 8]].charAt(row * 3 + x) == '1';
                    tile[column * 4 + x][y] = java.awt.Color.HSBtoRGB(hue,
                            back > 0.5F ? 0.3F : 0.95F, on ? glyph * fade : back * (0.5F + fade / 2));
                }
            }
        }
        BufferedImage image = new BufferedImage(16, 256, BufferedImage.TYPE_INT_ARGB);
        for (int frame = 0; frame < 16; frame++)
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++) {
                    int color = tile[x][(y - frame + 16) % 16];
                    // Auf hellem Grund (Quellblock) sind die Ziffern dunkel.
                    image.setRGB(x, frame * 16 + y, color);
                }
        ImageIO.write(image, "png", folder.resolve(name + ".png").toFile());
        Files.writeString(folder.resolve(name + ".png.mcmeta"), "{\"animation\":{\"frametime\":2}}");
    }
}
