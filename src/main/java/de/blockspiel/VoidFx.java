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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;

// Blockvoid: Mobs sind schwarze Geister mit weißen Augen; Licht und Abbrennen der Fackeln.
final class VoidFx {
    private record Light(ServerLevel level, BlockPos pos) {}

    private final Map<ServerPlayer, Light> lights = new HashMap<>();
    private final Map<Mob, List<Entity>> ghosts = new HashMap<>();

    private static final int BURN = 3 * 60 * 20;   // eine Fackel hält 3 Minuten

    private record Torch(ServerLevel level, BlockPos pos) {}

    private final Map<ServerPlayer, Integer> held = new HashMap<>();   // Restzeit der Fackel in der Hand
    private final Map<Torch, Integer> placed = new HashMap<>();        // Restzeit platzierter Fackeln
    private int scan;

    void tick(MinecraftServer server, boolean running) {
        if (!Blockspiel.voidActive) {
            clear();
            return;
        }
        Set<Mob> near = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = (ServerLevel) player.level();
            handLight(level, player);
            if (running) {
                burnHeld(server, player);
                if (scan % 20 == 0) findTorches(level, player.blockPosition());
            }
            near.addAll(level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32)));
        }
        if (running && ++scan % 20 == 0) burnPlaced();
        ghosts.entrySet().removeIf(e -> {
            boolean gone = !near.contains(e.getKey()) || !e.getKey().isAlive()
                    || e.getValue().stream().anyMatch(Entity::isRemoved);
            if (gone) e.getValue().forEach(Entity::discard);
            return gone;
        });
        for (Mob mob : near) {
            if (!mob.isAlive()) continue;
            // Den echten Mob verstecken, man sieht nur den Geist.
            if (server.getTickCount() % 20 == 0 || !ghosts.containsKey(mob))
                mob.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false));
            List<Entity> parts = ghosts.computeIfAbsent(mob, m -> create(server, m));
            for (Entity part : parts) {
                part.setPos(mob.getX(), mob.getY(), mob.getZ());
                part.setYRot(mob.getYHeadRot());
            }
        }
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

    // Der Geist: Körper, Kopf, drei Zipfel und die Augen genau auf dem Gesicht.
    private List<Entity> create(MinecraftServer server, Mob mob) {
        float h = Math.max(0.7F, mob.getBbHeight());
        float w = Mth.clamp(mob.getBbWidth(), 0.45F, 1.2F);
        List<Entity> parts = new ArrayList<>();
        box(server, mob, parts, -w / 2, h * 0.25F, -w / 2, w, h * 0.6F, w);
        box(server, mob, parts, -w * 0.38F, h * 0.85F, -w * 0.38F, w * 0.76F, h * 0.15F, w * 0.76F);
        for (int i = -1; i <= 1; i++)
            box(server, mob, parts, i * w * 0.36F - w * 0.14F, h * (i == 0 ? 0.02F : 0.1F), -w * 0.3F,
                    w * 0.28F, h * (i == 0 ? 0.23F : 0.15F), w * 0.6F);
        spawn(server, mob, parts, "text_display", "{text:\"\u25a0 \u25a0\",background:0,"
                + "brightness:{sky:15,block:15},teleport_duration:2,transformation:"
                + transformation(0, h * 0.62F, w / 2 + 0.02F, w * 1.2F, w * 1.2F, w * 1.2F) + "}");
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
        held.clear();
        placed.clear();
    }
}
