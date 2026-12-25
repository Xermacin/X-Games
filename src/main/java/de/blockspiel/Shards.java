package de.blockspiel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

// Lichtfragmente in Blockvoid: sammeln, drei davon im Inventar zünden = Astral-Scan.
final class Shards {
    private final List<BlockPos> shards = new ArrayList<>();
    private final Random random = new Random();
    private ServerLevel level;
    private int wait = 30 * 20;      // bis zum nächsten Fragment

    void tick(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        if (player.isSpectator() || !player.isAlive()) return;
        if (player.level() != level) {
            if (level == null) load(server);
            level = (ServerLevel) player.level();
            shards.clear();
        }
        // Klick auf den Splitter-Slot im Inventar.
        if (Blockspiel.igniteRequest) {
            Blockspiel.igniteRequest = false;
            if (Blockspiel.shardCount >= 3) ignite(server, player);
        }
        if (wait > 0) wait--;
        if (server.getTickCount() % 20 == 0) {
            BlockPos here = player.blockPosition();
            shards.removeIf(p -> p.distSqr(here) > 45 * 45);
            if (wait == 0 && shards.isEmpty()) place(here);   // immer nur eins
        }
        for (BlockPos p : new ArrayList<>(shards)) {
            double x = p.getX() + 0.5, y = p.getY() + 0.7, z = p.getZ() + 0.5;
            if (server.getTickCount() % 4 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, x, y, z, 2, 0.08, 0.25, 0.08, 0.005);
                level.sendParticles(ParticleTypes.END_ROD, x, y + 1.2, z, 1, 0, 0.3, 0, 0);
            }
            double dx = player.getX() - x, dy = player.getY() + 0.7 - y, dz = player.getZ() - z;
            if (dx * dx + dy * dy + dz * dz > 2.2) continue;
            shards.remove(p);
            Blockspiel.shardCount++;
            wait = 90 * 20;       // eineinhalb Minuten Pause
            save(server);
            sound(server, player, "minecraft:block.amethyst_block.chime", 1.2F);
            say(server, "Lichtfragment gesammelt: " + Blockspiel.shardCount
                    + (Blockspiel.shardCount >= 3 ? " (Welle im Inventar zünden)" : ""));
        }
    }

    // Sucht einen freien Platz mit festem Boden, 14 bis 26 Blöcke entfernt.
    private void place(BlockPos center) {
        for (int i = 0; i < 60; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = 14 + random.nextDouble() * 12;
            int x = center.getX() + (int) (Math.cos(angle) * distance);
            int z = center.getZ() + (int) (Math.sin(angle) * distance);
            for (int dy = 6; dy >= -8; dy--) {
                BlockPos p = new BlockPos(x, center.getY() + dy, z);
                if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                        && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()) {
                    shards.add(p);
                    return;
                }
            }
        }
    }

    private void ignite(MinecraftServer server, ServerPlayer player) {
        Blockspiel.shardCount -= 3;
        save(server);
        Blockspiel.scanStart = System.currentTimeMillis();
        sound(server, player, "minecraft:block.beacon.activate", 0.8F);
        sound(server, player, "minecraft:entity.warden.sonic_boom", 1.5F);
    }

    void clear() {
        shards.clear();
        level = null;
        wait = 30 * 20;
        Blockspiel.shardCount = 0;
        Blockspiel.igniteRequest = false;
        Blockspiel.scanStart = 0;
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-shards.txt");
    }

    private void save(MinecraftServer server) {
        try {
            Files.writeString(file(server), String.valueOf(Blockspiel.shardCount));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void load(MinecraftServer server) {
        try {
            if (Files.exists(file(server)))
                Blockspiel.shardCount = Integer.parseInt(Files.readString(file(server)).trim());
        } catch (IOException | NumberFormatException e) {
            e.printStackTrace();
        }
    }

    private static void sound(MinecraftServer server, ServerPlayer player, String id, float pitch) {
        String uuid = player.getStringUUID();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "execute at " + uuid + " run playsound " + id + " master " + uuid + " ~ ~ ~ 1 " + pitch);
    }

    private static void say(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }
}
