package de.blockspiel;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;

// Blockvoid: leuchtende Augen für Mobs und Licht von Fackeln in der Hand.
final class VoidFx {
    private record Light(ServerLevel level, BlockPos pos) {}

    private final Map<ServerPlayer, Light> lights = new HashMap<>();
    private final Map<Mob, Entity> eyes = new HashMap<>();

    void tick(MinecraftServer server) {
        if (!Blockspiel.voidActive) {
            clear();
            return;
        }
        Set<Mob> near = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = (ServerLevel) player.level();
            handLight(level, player);
            near.addAll(level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(32)));
        }
        eyes.entrySet().removeIf(e -> {
            boolean gone = !near.contains(e.getKey()) || !e.getKey().isAlive() || e.getValue().isRemoved();
            if (gone) e.getValue().discard();
            return gone;
        });
        for (Mob mob : near) {
            if (!mob.isAlive()) continue;
            Entity display = eyes.get(mob);
            if (display == null) {
                display = create(server, mob);
                if (display == null) continue;
                eyes.put(mob, display);
            }
            place(mob, display);
        }
    }

    private Entity create(MinecraftServer server, Mob mob) {
        ServerLevel level = (ServerLevel) mob.level();
        Entity display = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("text_display"))
                .create(level, EntitySpawnReason.TRIGGERED);
        if (display == null) return null;
        place(mob, display);
        level.addFreshEntity(display);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "data merge entity " + display.getStringUUID() + " {text:\"\u25a0 \u25a0\",background:0,"
                        + "brightness:{sky:15,block:15},teleport_duration:2,transformation:{"
                        + "translation:[0f,0f,0f],scale:[0.6f,0.6f,0.6f],"
                        + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}");
        return display;
    }

    // Kurz vor das Gesicht setzen, in Blickrichtung des Kopfes.
    private void place(Mob mob, Entity display) {
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
        double front = switch (type) {
            case "cow", "mooshroom", "horse", "donkey", "mule" -> 0.9;
            case "pig", "sheep", "goat", "wolf" -> 0.8;
            case "spider", "cave_spider" -> 1.0;
            case "creeper", "zombie", "skeleton", "husk", "drowned", "stray" -> 0.27;
            default -> mob.getBbWidth() / 2 + 0.03;
        };
        if (mob.isBaby()) front *= 0.6;
        float yaw = mob.getYHeadRot();
        double rad = Math.toRadians(yaw);
        display.setPos(mob.getX() - Math.sin(rad) * front, mob.getEyeY() - 0.08,
                mob.getZ() + Math.cos(rad) * front);
        display.setYRot(yaw);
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
        eyes.values().forEach(Entity::discard);
        eyes.clear();
    }
}
