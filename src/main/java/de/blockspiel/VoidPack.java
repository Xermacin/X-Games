package de.blockspiel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

// Blockvoid: ein selbst erzeugtes Paket, dessen Shader alles schwarz-weiß zeichnen.
final class VoidPack {
    private static final String ID = "file/blockvoid";
    private static final String[] SHADERS = {"terrain", "block", "entity", "item", "particle", "clouds"};

    private static boolean broken;

    static void tick(Minecraft client) {
        if (broken) return;
        try {
            update(client);
        } catch (Exception e) {
            broken = true;
            e.printStackTrace();
        }
    }

    private static void update(Minecraft client) throws IOException {
        boolean wanted = client.player != null && Blockspiel.voidActive;
        boolean active = client.getResourcePackRepository().getSelectedIds().contains(ID);
        if (wanted && !active && client.gui.screen() == null) {
            build(client);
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
        // Alte Dateien (schwarze Texturen) wegräumen.
        if (Files.exists(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
        Path folder = root.resolve("assets/minecraft/shaders/core");
        Files.createDirectories(folder);
        Files.writeString(root.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":\"Blockvoid\",\"min_format\":65,\"max_format\":999}}");
        for (String name : SHADERS) {
            Identifier id = Identifier.parse("minecraft:shaders/core/" + name + ".fsh");
            // Unterste Ebene = der originale Shader von Minecraft.
            Resource original = client.getResourceManager().getResourceStack(id).get(0);
            try (InputStream in = original.open()) {
                String code = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                Files.writeString(folder.resolve(name + ".fsh"), gray(code));
            }
        }
    }

    // Die alte main-Funktion läuft zuerst, danach wird die Farbe zu Grau.
    private static String gray(String code) {
        return code.replace("void main()", "void colored_main()") + """

                void main() {
                    colored_main();
                #ifndef OIT_ALPHA_ONLY
                    fragColor.rgb = vec3(dot(fragColor.rgb, vec3(0.299, 0.587, 0.114)));
                #endif
                }
                """;
    }
}
