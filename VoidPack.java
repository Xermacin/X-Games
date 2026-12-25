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
    private static int seen = -1;

    // Helligkeit nur durch Lichtquellen: ohne Licht ganz schwarz, eine Fackel reicht etwa 5 Blöcke.
    private static final String LIGHTMAP = """
            #version 330
            #extension GL_ARB_separate_shader_objects : require

            layout(std140) uniform LightmapInfo {
                float SkyFactor;
                float BlockFactor;
                float NightVisionFactor;
                float DarknessScale;
                float BossOverlayWorldDarkeningFactor;
                float BrightnessFactor;
                vec3 BlockLightTint;
                vec3 SkyLightColor;
                vec3 AmbientColor;
                vec3 NightVisionColor;
            } lightmapInfo;

            layout(location = 0) in vec2 texCoord;

            layout(location = 0) out vec4 fragColor;

            void main() {
                float level = floor(texCoord.x * 16);
                float light = clamp((level - 7.0) / 6.0, 0.0, 1.0) + lightmapInfo.BrightnessFactor * 0.0;
                fragColor = vec4(vec3(light), 1.0);
            }
            """;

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
        if (wanted && (!active || seen != Blockspiel.voidVersion) && client.gui.screen() == null) {
            seen = Blockspiel.voidVersion;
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
        Files.writeString(folder.resolve("lightmap.fsh"), LIGHTMAP);
        for (String name : SHADERS) {
            Identifier id = Identifier.parse("minecraft:shaders/core/" + name + ".fsh");
            // Unterste Ebene = der originale Shader von Minecraft.
            Resource original = client.getResourceManager().getResourceStack(id).get(0);
            try (InputStream in = original.open()) {
                String code = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                if (name.equals("entity")) code = mobShader(code);
                else {
                    if (name.equals("terrain")) code = zoneInput(code);
                    code = gray(code, name.equals("terrain"));
                    if (name.equals("terrain")) code = scan(code);
                    // Türkise Partikel (die gesuchten Blöcke) behalten ihre Farbe.
                    if (name.equals("particle")) code = code.replace("fragColor.rgb = vec3(dot(",
                            "if (!(fragColor.b > 0.55 && fragColor.r < 0.6)) fragColor.rgb = vec3(dot(");
                }
                Files.writeString(folder.resolve(name + ".fsh"), code);
            }
        }
        writeTerrainVertex(client, folder);
        MobSkins.write(client, root);
    }

    // Blöcke in einer Farbzone behalten ihre Farbe und sind auch ohne Fackel hell.
    private static void writeTerrainVertex(Minecraft client, Path folder) throws IOException {
        Identifier id = Identifier.parse("minecraft:shaders/core/terrain.vsh");
        Resource original = client.getResourceManager().getResourceStack(id).get(0);
        StringBuilder check = new StringBuilder("float edge = 10000.0;\n");
        var zones = Blockspiel.colorZones;
        for (int[] z : zones.subList(Math.max(0, zones.size() - 200), zones.size())) {
            check.append("edge = min(edge, length(Position + vec3(ChunkPosition - ivec3(")
                    .append(z[0]).append(", ").append(z[1]).append(", ").append(z[2])
                    .append(")) - vec3(0.5)) - ").append(z[3]).append(".0);\n");
        }
        // Farbe -> breiter hell grauer Ring (8 Blöcke) -> weicher Verlauf ins Schwarze (10 Blöcke).
        check.append("zoneColor = 1.0 - smoothstep(-2.0, 2.0, edge);\n")
                .append("#ifndef OIT_ALPHA_ONLY\n")
                .append("vertexColor.rgb = max(vertexColor.rgb, Color.rgb * (1.0 - smoothstep(8.0, 18.0, edge)));\n")
                .append("#endif\n");
        try (InputStream in = original.open()) {
            String code = new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("void main()", "layout(location = 5) out float zoneColor;\n\nvoid main()")
                    .replace("void main()", "layout(location = 6) out vec3 scanPos;\n\nvoid main()")
                    .replace("texCoord0 = UV0;", "texCoord0 = UV0;\nscanPos = Position;\n" + check);
            Files.writeString(folder.resolve("terrain.vsh"), code);
        }
    }

    // Mobs sind schwarz mit weißen Augen; nach dem Horn sieht man die nahen in Schwarz-Weiß.
    // Das Signal kommt über FogSkyEnd (kleiner als 1 = Reichweite / 100), siehe SkyMixin.
    private static String mobShader(String code) {
        return code.replace("void main()", "void colored_main()") + """

                void main() {
                    colored_main();
                #ifndef OIT_ALPHA_ONLY
                    vec4 texel = texture(Sampler0, texCoord0);
                    float mark = texel.a * 255.0;
                    bool shown = FogSkyEnd < 1.0 && sphericalVertexDistance <= FogSkyEnd * 100.0;
                    vec3 weights = vec3(0.299, 0.587, 0.114);
                    if (abs(mark - 252.0) < 0.5) fragColor = vec4(1.0);
                    else if (abs(mark - 253.0) < 0.5)
                        fragColor.rgb = shown ? vec3(dot(texel.rgb, weights)) : vec3(0.0);
                    else fragColor.rgb = vec3(dot(fragColor.rgb, weights));
                    if (FogSkyEnd < 0.0 && sphericalVertexDistance <= -FogSkyEnd * 100.0)
                        fragColor.rgb = vec3(0.2, 0.75, 0.85);
                #endif
                }
                """;
    }

    private static String scan(String code) {
        return code.replace("void colored_main()", "layout(location = 6) in vec3 scanPos;\n\nvoid colored_main()")
                .replace("colored_main();\n", """
                        colored_main();
                        #ifndef OIT_ALPHA_ONLY
                        float reach = -FogSkyEnd * 100.0;
                        if (FogSkyEnd < 0.0 && sphericalVertexDistance <= reach) {
                            // Astral-Scan: nur die Blockkanten leuchten.
                            vec3 d = min(fract(scanPos), 1.0 - fract(scanPos));
                            float second = max(min(d.x, d.y), min(max(d.x, d.y), d.z));
                            float width = clamp(sphericalVertexDistance * 0.0025, 0.03, 0.12);
                            float line = 1.0 - smoothstep(width * 0.5, width, second);
                            vec3 near = vec3(0.3, 1.0, 1.0);
                            vec3 far = vec3(0.65, 0.35, 1.0);
                            vec3 astral = mix(near, far, clamp(sphericalVertexDistance / 48.0, 0.0, 1.0));
                            float front = 1.0 - smoothstep(0.0, 4.0, reach - sphericalVertexDistance);
                            if (reach > 63.0) front = 0.0;
                            fragColor.rgb = vec3(0.015, 0.0, 0.05) + astral * line + astral * front * 0.8;
                        } else
                        #endif
                        """);
    }

    private static String zoneInput(String code) {
        return code.replace("void main()", "layout(location = 5) in float zoneColor;\n\nvoid main()");
    }

    // Die alte main-Funktion läuft zuerst, danach wird die Farbe zu Grau.
    private static String gray(String code, boolean zones) {
        String gray = "vec3(dot(fragColor.rgb, vec3(0.299, 0.587, 0.114)))";
        String result = zones ? "mix(" + gray + ", fragColor.rgb, zoneColor)" : gray;
        return code.replace("void main()", "void colored_main()") + """

                void main() {
                    colored_main();
                #ifndef OIT_ALPHA_ONLY
                    fragColor.rgb = RESULT;
                #endif
                }
                """.replace("RESULT", result);
    }
}
