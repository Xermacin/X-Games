package de.blockspiel;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

// Blockvoid: ein selbst erzeugtes Texturpaket, in dem alles schwarz ist.
final class VoidPack {
    private static final String ID = "file/blockvoid";
    private static int seen = -1;

    private static boolean broken;

    static void tick(Minecraft client) {
        if (broken) return;
        try {
            update(client);
        } catch (Exception e) {
            broken = true;
            e.printStackTrace();
            if (client.player != null && client.player.connection != null) Blockspiel.voidActive = false;
        }
    }

    private static void update(Minecraft client) {
        boolean wanted = client.player != null && Blockspiel.voidActive;
        boolean active = client.getResourcePackRepository().getSelectedIds().contains(ID);
        if (wanted && client.gui.screen() == null && (!active || seen != Blockspiel.voidVersion)) {
            seen = Blockspiel.voidVersion;
            try {
                build(client);
            } catch (IOException e) {
                e.printStackTrace();
                return;
            }
            client.getResourcePackRepository().reload();
            client.getResourcePackRepository().addPack(ID);
            client.reloadResourcePacks();
        } else if (!wanted && active) {
            client.getResourcePackRepository().removePack(ID);
            client.reloadResourcePacks();
        }
    }

    private static void build(Minecraft client) throws IOException {
        Path root = client.getResourcePackDirectory().resolve("blockvoid");
        Files.createDirectories(root);
        Files.writeString(root.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Blockvoid\",\"min_format\":65,\"max_format\":999}}");
        for (String folder : new String[] {"textures/block", "textures/item", "textures/entity"}) {
            for (Identifier id : client.getResourceManager()
                    .listResources(folder, i -> i.getPath().endsWith(".png")).keySet()) {
                Path target = root.resolve("assets").resolve(id.getNamespace()).resolve(id.getPath());
                boolean visible = folder.equals("textures/entity") ? Blockspiel.mobsVisible
                        : folder.equals("textures/item") && Blockspiel.itemsVisible || revealed(id.getPath());
                if (visible) {
                    Files.deleteIfExists(target);
                } else if (!Files.exists(target)) {
                    // Unterste Ebene = Original, nicht unsere schwarze Kopie.
                    Resource original = client.getResourceManager().getResourceStack(id).get(0);
                    black(original, target);
                }
            }
        }
    }

    // Gehört die Textur zu einem gefundenen Block? Der längste passende Blockname zählt.
    private static boolean revealed(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
        String owner = "";
        for (Identifier block : BuiltInRegistries.BLOCK.keySet()) {
            String n = block.getPath();
            if (n.length() > owner.length() && (name.equals(n) || name.startsWith(n + "_"))) owner = n;
        }
        return Blockspiel.revealed.contains(owner);
    }

    // Farbe weg, Durchsichtigkeit bleibt.
    private static void black(Resource resource, Path target) throws IOException {
        try (InputStream in = resource.open()) {
            BufferedImage image = ImageIO.read(in);
            if (image == null) return;
            BufferedImage result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int x = 0; x < image.getWidth(); x++)
                for (int y = 0; y < image.getHeight(); y++)
                    result.setRGB(x, y, image.getRGB(x, y) & 0xFF000000);
            Files.createDirectories(target.getParent());
            ImageIO.write(result, "png", target.toFile());
        }
    }
}
