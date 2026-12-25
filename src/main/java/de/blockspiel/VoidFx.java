package de.blockspiel;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;

// Blockvoid: schwarze Zipfel an den Mobs, Horn, Licht und Abbrennen der Fackeln.
final class VoidFx {
    private record Light(ServerLevel level, BlockPos pos) {}

    private final Map<ServerPlayer, Light> lights = new HashMap<>();
    private final Map<Mob, List<Entity>> ghosts = new HashMap<>();

    private static final int BURN = 3 * 60 * 20;   // eine Fackel hält 3 Minuten

    private record Torch(ServerLevel level, BlockPos pos) {}

    private final Map<ServerPlayer, Integer> held = new HashMap<>();   // Restzeit der Fackel in der Hand
    private final Map<Torch, Integer> placed = new HashMap<>();        // Restzeit platzierter Fackeln
    private int scan;

    private final Map<ServerPlayer, Integer> revealing = new HashMap<>();   // Restzeit des Horns
    private final Set<ServerPlayer> blowing = new HashSet<>();
    private boolean barShown = true;   // räumt auch eine alte Leiste weg

    void tick(MinecraftServer server, boolean running, int cooldownSeconds, int radius) {
        if (!Blockspiel.voidActive) {
            clear();
            if (barShown) command(server, "bossbar remove blockspiel:torch");
            barShown = false;
            return;
        }
        Set<Mob> near = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = (ServerLevel) player.level();
            handLight(level, player);
            horn(player, cooldownSeconds, radius);
            if (server.getTickCount() % 10 == 0) torchBar(server, player);
            if (running) {
                burnHeld(server, player);
                if (scan % 20 == 0) findTorches(level, player.blockPosition());
            }
            near.addAll(level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(48)));
        }
        if (running && ++scan % 20 == 0) burnPlaced();
        ghosts.entrySet().removeIf(e -> {
            boolean gone = !near.contains(e.getKey()) || !e.getKey().isAlive() || e.getKey().isInvisible()
                    || e.getValue().stream().anyMatch(Entity::isRemoved);
            if (gone) e.getValue().forEach(Entity::discard);
            return gone;
        });
        for (Mob mob : near) {
            if (!mob.isAlive() || mob.isInvisible()) continue;
            // Im Nether greift nichts an.
            if (mob.level().dimension() == Level.NETHER) mob.setTarget(null);
            List<Entity> parts = ghosts.computeIfAbsent(mob, m -> create(server, m));
            for (Entity part : parts) {
                part.setPos(mob.getX(), mob.getY(), mob.getZ());
                part.setYRot(mob.yBodyRot);
            }
        }
    }

    // Horn blasen: 5 Sekunden Mobs im Umkreis sehen, danach Abklingzeit.
    private void horn(ServerPlayer player, int cooldownSeconds, int radius) {
        boolean blows = player.isUsingItem() && player.getUseItem().is(Items.GOAT_HORN);
        if (blows && blowing.add(player) && !revealing.containsKey(player)) {
            revealing.put(player, 5 * 20);
            Blockspiel.revealRadius = radius;
            player.getCooldowns().addCooldown(player.getUseItem(), (5 + cooldownSeconds) * 20);
        }
        if (!blows) blowing.remove(player);
        Integer left = revealing.get(player);
        if (left == null) return;
        if (left > 1) {
            revealing.put(player, left - 1);
        } else {
            revealing.remove(player);
            Blockspiel.revealRadius = 0;
        }
    }

    // Leiste oben: so lange brennt die Fackel in der Hand noch.
    private void torchBar(MinecraftServer server, ServerPlayer player) {
        boolean holds = isTorch(player.getMainHandItem()) || isTorch(player.getOffhandItem());
        if (!holds) {
            command(server, "bossbar set blockspiel:torch visible false");
            return;
        }
        int seconds = (held.getOrDefault(player, BURN) + 19) / 20;
        command(server, "bossbar add blockspiel:torch \"Fackel\"");
        command(server, "bossbar set blockspiel:torch max " + BURN / 20);
        command(server, "bossbar set blockspiel:torch value " + seconds);
        command(server, String.format(Locale.ROOT, "bossbar set blockspiel:torch name \"Fackel: %d:%02d\"",
                seconds / 60, seconds % 60));
        command(server, "bossbar set blockspiel:torch color white");
        command(server, "bossbar set blockspiel:torch players @a");
        command(server, "bossbar set blockspiel:torch visible true");
        barShown = true;
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static boolean isTorch(String name) {
        return name.endsWith("torch") && !name.startsWith("redstone");
    }

    private static boolean isTorch(ItemStack stack) {
        return isTorch(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }

    private void burnHeld(MinecraftServer server, ServerPlayer player) {
        ItemStack stack = isTorch(player.getMainHandItem()) ? player.getMainHandItem() : player.getOffhandItem();
        if (!isTorch(stack)) return;
        int left = held.getOrDefault(player, BURN) - 1;
        if (left > 0) {
            held.put(player, left);
            return;
        }
        held.remove(player);
        stack.shrink(1);
        player.sendSystemMessage(Component.literal("Deine Fackel ist abgebrannt!"));
    }

    private void findTorches(ServerLevel level, BlockPos center) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-8, -5, -8), center.offset(8, 5, 8))) {
            if (isTorch(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath()))
                placed.putIfAbsent(new Torch(level, pos.immutable()), BURN);
        }
    }

    // Läuft einmal pro Sekunde.
    private void burnPlaced() {
        placed.entrySet().removeIf(e -> {
            Torch torch = e.getKey();
            if (!torch.level().isLoaded(torch.pos())) return false;
            var block = torch.level().getBlockState(torch.pos()).getBlock();
            if (!isTorch(BuiltInRegistries.BLOCK.getKey(block).getPath())) return true;
            int left = e.getValue() - 20;
            e.setValue(left);
            if (left > 0) return false;
            torch.level().setBlock(torch.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            return true;
        });
    }

    // Infizierter Look: spitze schwarze Zacken, die aus dem Rücken wachsen.
    private List<Entity> create(MinecraftServer server, Mob mob) {
        float h = Math.max(0.4F, mob.getBbHeight());
        float w = Mth.clamp(mob.getBbWidth(), 0.4F, 1.4F);
        boolean upright = h > w * 1.6F;   // Zweibeiner oder Vierbeiner
        List<Entity> parts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            float x = (i % 2 == 0 ? -0.12F : 0.12F) * w;
            float y = upright ? h * (0.72F - i * 0.09F) : h * 0.8F;
            float z = upright ? -w * 0.2F : w * (0.4F - i * 0.27F);
            float size = (upright ? h * 0.1F : h * 0.14F) * (i == 1 || i == 2 ? 1.3F : 1.0F);
            // Drei immer dünnere Stücke ergeben eine Spitze, schräg nach hinten oben.
            for (int part = 0; part < 3; part++) {
                float thick = 0.11F - part * 0.035F;
                box(server, mob, parts, x - thick / 2, y + part * size * (upright ? 0.55F : 0.9F),
                        z - part * size * (upright ? 0.8F : 0.35F) - thick / 2, thick, size, thick);
            }
        }
        return parts;
    }

    private void box(MinecraftServer server, Mob mob, List<Entity> parts,
                     float x, float y, float z, float dx, float dy, float dz) {
        spawn(server, mob, parts, "block_display", "{block_state:{id:\"minecraft:black_concrete\"},"
                + "teleport_duration:2,transformation:" + transformation(x, y, z, dx, dy, dz) + "}");
    }

    private static String transformation(float x, float y, float z, float dx, float dy, float dz) {
        return String.format(Locale.ROOT, "{translation:[%.3ff,%.3ff,%.3ff],scale:[%.3ff,%.3ff,%.3ff],"
                + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}", x, y, z, dx, dy, dz);
    }

    private void spawn(MinecraftServer server, Mob mob, List<Entity> parts, String type, String data) {
        ServerLevel level = (ServerLevel) mob.level();
        Entity display = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(type))
                .create(level, EntitySpawnReason.TRIGGERED);
        if (display == null) return;
        display.setPos(mob.getX(), mob.getY(), mob.getZ());
        display.setYRot(mob.getYHeadRot());
        level.addFreshEntity(display);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "data merge entity " + display.getStringUUID() + " " + data);
        parts.add(display);
    }

    // Unsichtbarer Lichtblock beim Spieler, solange er eine Lichtquelle hält.
    private void handLight(ServerLevel level, ServerPlayer player) {
        boolean holds = Math.max(power(player.getMainHandItem()), power(player.getOffhandItem())) > 0;
        int power = holds ? 14 : 0;   // wie eine Fackel
        BlockPos head = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        Light old = lights.get(player);
        boolean same = old != null && old.level() == level && old.pos().equals(head)
                && level.getBlockState(head).getBlock() == Blocks.LIGHT
                && level.getBlockState(head).getValue(LightBlock.LEVEL) == power;
        if (same) return;
        if (old != null) {
            remove(old);
            lights.remove(player);
        }
        if (power > 0 && level.getBlockState(head).isAir()) {
            level.setBlock(head, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, power), Block.UPDATE_ALL);
            lights.put(player, new Light(level, head));
        }
    }

    private static int power(ItemStack stack) {
        return Block.byItem(stack.getItem()).defaultBlockState().getLightEmission();
    }

    private static void remove(Light light) {
        if (light.level().getBlockState(light.pos()).getBlock() == Blocks.LIGHT)
            light.level().setBlock(light.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    void clear() {
        lights.values().forEach(VoidFx::remove);
        lights.clear();
        ghosts.values().forEach(parts -> parts.forEach(Entity::discard));
        ghosts.clear();
        revealing.clear();
        blowing.clear();
        Blockspiel.revealRadius = 0;
        held.clear();
        placed.clear();
    }
}
