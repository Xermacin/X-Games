package de.blockspiel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

// BLOCKDIGITAL: erzeugte Welten in der Leere des Endes. Der Quellblock führt in die nächste.
final class Digital {
    static volatile boolean inside;      // der Client lädt dann die Texturen
    static volatile long seed;           // bestimmt Aussehen und Name der Dimension

    private static final int CX = 700, CZ = 0, BASE = 80;
    private boolean active;
    private int difficulty;
    private int number = 1;
    private int column = -1;             // Fortschritt beim Bauen, -1 = fertig
    private BlockPos source;
    private double backX, backY, backZ;
    private String backDim = "minecraft:overworld";
    private int grace;

    boolean active() {
        return active;
    }

    private int radius() {
        return new int[] {32, 48, 64}[difficulty];
    }

    void start(MinecraftServer server, int level) {
        ServerPlayer player = host(server);
        if (player == null) return;
        active = true;
        difficulty = level;
        number = 1;
        seed = new Random().nextLong();
        Blockspiel.started = true;
        enter(server, player);
        build(server);
    }

    // K: zurück in die echte Welt und wieder hinein.
    void toggle(MinecraftServer server) {
        ServerPlayer player = host(server);
        if (player == null) return;
        if (inside) {
            leave(server, player);
        } else {
            enter(server, player);
            if (column < 0) platform(server, player);
            else build(server);
        }
    }

    private void enter(MinecraftServer server, ServerPlayer player) {
        if (player.level().dimension() != Level.END) {
            backX = player.getX();
            backY = player.getY();
            backZ = player.getZ();
            backDim = player.level().dimension() == Level.NETHER ? "minecraft:the_nether" : "minecraft:overworld";
        }
        inside = true;
        grace = 100;
    }

    private void leave(MinecraftServer server, ServerPlayer player) {
        inside = false;
        run(server, "execute in minecraft:the_end run kill @e[tag=bs_digi]");
        run(server, "execute in " + backDim + " run tp " + player.getStringUUID()
                + " " + backX + " " + backY + " " + backZ);
    }

    // Start-Plattform in der Mitte.
    private void platform(MinecraftServer server, ServerPlayer player) {
        ServerLevel end = server.getLevel(Level.END);
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++) {
                end.setBlock(new BlockPos(CX + x, BASE + 14, CZ + z), DigiContent.WORLD[theme()][1].defaultBlockState(), 2);
                for (int y = 15; y <= 18; y++)
                    end.setBlock(new BlockPos(CX + x, BASE + y, CZ + z), Blocks.AIR.defaultBlockState(), 2);
            }
        run(server, "execute in minecraft:the_end run tp " + player.getStringUUID()
                + " " + (CX + 0.5) + " " + (BASE + 15) + " " + (CZ + 0.5));
    }

    private void build(MinecraftServer server) {
        ServerPlayer player = host(server);
        run(server, "execute in minecraft:the_end run kill @e[tag=bs_digi]");
        platform(server, player);
        Random random = new Random(seed);
        int r = radius();
        // Der Quellblock: irgendwo, je schwerer desto tiefer vergraben.
        int x, z, top;
        do {
            x = random.nextInt(2 * r) - r;
            z = random.nextInt(2 * r) - r;
            top = height(x, z);
        } while (top < 0 || x * x + z * z < r * r / 4);
        source = new BlockPos(CX + x, BASE + top - difficulty, CZ + z);
        column = 0;
        say(server, "Dimension " + number + ": " + name() + " wird geladen ...");
    }

    // Die fünf Arten wechseln sich der Reihe nach ab.
    private int theme() {
        return (number - 1) % 5;
    }

    // Geländehöhe einer Spalte, -1 = Loch. Jede Dimension hat eine von fünf Formen.
    private int height(int x, int z) {
        int shape = theme();
        double a = (seed >>> 8 & 1023) / 100.0, b = (seed >>> 20 & 1023) / 100.0;
        double wave = Math.sin(x / 7.0 + a) + Math.cos(z / 9.0 + b) + Math.sin((x + z) / 13.0);
        int cell = Math.floorMod((int) ((x / 4) * 7349 + (z / 4) * 9151 + seed), 17);
        return switch (shape) {
            case 0 -> (int) (6 + wave * 2.5);                                  // Hügel
            case 1 -> wave > -0.3 ? (int) (5 + wave * 2) : -1;                 // Inseln
            case 2 -> 2 + (cell < 4 ? cell * 3 + 3 : 0);                       // Würfeltürme
            case 3 -> Math.abs(wave) < 0.5 ? 1 : (int) (8 + Math.signum(wave) * 3);   // Schluchten
            default -> (int) (4 + Math.abs(wave) * 3) / 3 * 3;                 // Stufen
        };
    }

    private void buildColumns(MinecraftServer server) {
        ServerLevel end = server.getLevel(Level.END);
        int r = 64, size = 2 * r;        // immer das größte Feld räumen
        for (int i = 0; i < 400 && column < size * size; i++, column++) {
            int x = column % size - r, z = column / size - r;
            boolean field = Math.abs(x) < radius() && Math.abs(z) < radius();
            int top = field ? height(x, z) : -1;
            Random random = new Random(seed ^ (x * 341873128712L + z * 132897987541L));
            // Ab und zu ragt eine Säule aus einem Baustein heraus.
            int pillar = top >= 0 && random.nextInt(60) == 0 ? 1 + random.nextInt(4) : 0;
            Block pillarBlock = DigiContent.WORLD[theme()][10 + random.nextInt(12)];
            for (int y = -4; y <= 24; y++) {
                if (y == 14 && Math.abs(x) <= 2 && Math.abs(z) <= 2) break;   // Plattform bleibt
                BlockPos pos = new BlockPos(CX + x, BASE + y, CZ + z);
                BlockState state = Blocks.AIR.defaultBlockState();
                if (y <= top && y >= -2) {
                    int roll = random.nextInt(100);
                    Block[] set = DigiContent.WORLD[theme()];
                    // Oben Flecken aus Bausteinen, darunter acht verschiedene Erze.
                    int patch = Math.floorMod((int) ((Math.floorDiv(x, 5) * 7349L + Math.floorDiv(z, 5) * 9151L + seed) % 100003), 28);
                    Block block = y == top ? (patch < 12 ? set[10 + patch] : set[1])
                            : roll < 10 ? set[2 + random.nextInt(8)] : set[0];
                    state = block.defaultBlockState();
                }
                if (y > top && y <= top + pillar) state = pillarBlock.defaultBlockState();
                if (pos.equals(source)) state = DigiContent.source.defaultBlockState();
                if (end.getBlockState(pos) != state) end.setBlock(pos, state, 2);
            }
        }
        if (column >= size * size) {
            column = -1;
            say(server, "Willkommen in " + name() + ". Finde den Quellblock!");
        }
    }

    void tick(MinecraftServer server) {
        if (!active || !inside) return;
        ServerPlayer player = host(server);
        if (player == null || !player.isAlive()) return;
        if (grace > 0) grace--;
        else if (player.level().dimension() != Level.END) {   // gestorben oder weg
            inside = false;
            say(server, "Du hast die digitale Welt verlassen. K bringt dich zurück.");
            return;
        }
        if (player.level().dimension() != Level.END) return;
        if (player.getY() < BASE - 25) platform(server, player);   // abgestürzt
        if (column >= 0) {
            buildColumns(server);
            return;
        }
        if (server.getTickCount() % 60 == 0) spawnMob(server, player);

        // Hinweis: nur auf Einfach und Mittel, und nur wenn man schon nah ist.
        int hint = new int[] {20, 8, 0}[difficulty];
        double distance = Math.sqrt(player.blockPosition().distSqr(source));
        if (distance < hint && server.getTickCount() % 20 == 0)
            player.sendOverlayMessage(Component.literal(distance < hint / 2.0
                    ? "Signal: SEHR STARK" : "Signal: schwach"));
    }

    // Vom Abbau-Ereignis: der Quellblock öffnet die nächste Dimension. Erze droppen von selbst.
    void broke(MinecraftServer server, Player player, BlockPos pos, BlockState state) {
        if (!active || !inside || column >= 0 || player.level().dimension() != Level.END) return;
        if (pos.equals(source)) {
            number++;
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            run(server, "execute at " + player.getStringUUID()
                    + " run playsound minecraft:block.end_portal.spawn master @a ~ ~ ~ 1 1.5");
            build(server);
            return;
        }
    }

    private void spawnMob(MinecraftServer server, ServerPlayer player) {
        ServerLevel end = server.getLevel(Level.END);
        int max = new int[] {4, 8, 12}[difficulty];
        int count = 0;
        for (var entity : end.getAllEntities())
            if (entity instanceof Mob mob && mob.isAlive() && mob.hasCustomName()) count++;
        if (count >= max) return;
        Random random = new Random();
        int x = player.blockPosition().getX() - CX + random.nextInt(33) - 16;
        int z = player.blockPosition().getZ() - CZ + random.nextInt(33) - 16;
        if (Math.abs(x) >= radius() || Math.abs(z) >= radius() || x * x + z * z < 36) return;
        int top = height(x, z);
        if (top < 0) return;

        // Jede Dimension hat eigene Arten: Grundform, Größe und Name kommen aus dem Seed.
        int kind = random.nextInt(3);
        Random species = new Random(seed + kind);
        String base = new String[] {"zombie", "husk", "skeleton", "spider"}[species.nextInt(4)];
        double scale = 0.6 + species.nextInt(13) / 10.0;
        run(server, "execute in minecraft:the_end run summon minecraft:" + base + " " + (CX + x + 0.5) + " "
                + (BASE + top + 1) + " " + (CZ + z + 0.5) + " {Tags:[\"bs_digi\",\"bs_new\"],CustomName:\""
                + word(kind + 7) + "\",Glowing:1b}");
        String id = "@e[tag=bs_new,limit=1]";
        run(server, "execute in minecraft:the_end run attribute " + id + " minecraft:scale base set " + scale);
        String[][] parts = {{"head", "helmet"}, {"chest", "chestplate"}, {"legs", "leggings"}, {"feet", "boots"}};
        if (!base.equals("spider"))
            for (String[] part : parts)
                run(server, "execute in minecraft:the_end run item replace entity " + id + " armor." + part[0]
                        + " with minecraft:netherite_" + part[1] + "[equippable={slot:\"" + part[0]
                        + "\",asset_id:\"blockspiel:digi" + kind + "\"}]");
        run(server, "execute in minecraft:the_end run tag " + id + " remove bs_new");
    }

    private String word(int salt) {
        String[] a = {"Nul", "Byt", "Xor", "Pix", "Hex", "Kry", "Vek", "Qua", "Zyl", "Gli", "Mor", "Syn"};
        String[] b = {"ar", "on", "ix", "um", "ek", "or", "yte", "ane", "oid", "ux"};
        Random random = new Random(seed * 31 + salt);
        return a[random.nextInt(a.length)] + b[random.nextInt(b.length)];
    }

    private String name() {
        return DigiContent.THEMES[theme()] + "-" + Math.floorMod(seed, 9973L);
    }

    void reset() {
        active = inside = false;
        column = -1;
    }

    private Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-digital.txt");
    }

    void save(MinecraftServer server) {
        try {
            if (active) {
                // Ein halb gebautes Feld wird beim Laden neu gebaut.
                Files.writeString(file(server), difficulty + " " + number + " " + seed + " " + inside + " "
                        + (column >= 0) + " " + source.getX() + " " + source.getY() + " " + source.getZ() + " "
                        + backX + " " + backY + " " + backZ + " " + backDim);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        reset();
    }

    void load(MinecraftServer server) {
        reset();
        try {
            if (!Files.exists(file(server))) return;
            String[] s = Files.readString(file(server)).trim().split(" ");
            difficulty = Integer.parseInt(s[0]);
            number = Integer.parseInt(s[1]);
            seed = Long.parseLong(s[2]);
            inside = Boolean.parseBoolean(s[3]);
            column = Boolean.parseBoolean(s[4]) ? 0 : -1;
            source = new BlockPos(Integer.parseInt(s[5]), Integer.parseInt(s[6]), Integer.parseInt(s[7]));
            backX = Double.parseDouble(s[8]);
            backY = Double.parseDouble(s[9]);
            backZ = Double.parseDouble(s[10]);
            backDim = s[11];
            grace = 100;
            active = true;
            Blockspiel.started = true;
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
    }

    private static ServerPlayer host(MinecraftServer server) {
        var players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    private static void say(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
