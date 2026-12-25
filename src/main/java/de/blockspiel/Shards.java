package de.blockspiel;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

// Lichtfragmente in Blockvoid: drei sammeln, dann schleichen = Astral-Scan.
final class Shards {
    private final List<BlockPos> shards = new ArrayList<>();
    private final Random random = new Random();
    private ServerLevel level;
    private int collected;
    private int pause;

    void tick(MinecraftServer server) {
        if (server.getPlayerList().getPlayers().isEmpty()) return;
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        if (player.isSpectator() || !player.isAlive()) return;
        if (player.level() != level) {
            level = (ServerLevel) player.level();
            shards.clear();
        }
        if (pause > 0) {          // während und kurz nach der Welle gibt es keine neuen
            pause--;
            return;
        }
        if (collected >= 3) {
            if (player.isShiftKeyDown()) ignite(server, player);
            return;
        }
        if (server.getTickCount() % 20 == 0) {
            BlockPos here = player.blockPosition();
            shards.removeIf(p -> p.distSqr(here) > 40 * 40);
            if (shards.size() < 3 - collected) place(here);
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
            collected++;
            sound(server, player, "minecraft:block.amethyst_block.chime", 1.2F);
            say(server, collected < 3 ? "Lichtfragment " + collected + "/3"
                    : "3/3 Lichtfragmente! Schleiche, um die Welle zu zünden.");
        }
    }

    // Sucht einen freien Platz mit festem Boden, 8 bis 18 Blöcke entfernt.
    private void place(BlockPos center) {
        for (int i = 0; i < 60; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = 8 + random.nextDouble() * 10;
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
        collected = 0;
        pause = 20 * 20;
        shards.clear();
        Blockspiel.scanStart = System.currentTimeMillis();
        sound(server, player, "minecraft:block.beacon.activate", 0.8F);
        sound(server, player, "minecraft:entity.warden.sonic_boom", 1.5F);
    }

    void clear() {
        shards.clear();
        collected = pause = 0;
        Blockspiel.scanStart = 0;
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
