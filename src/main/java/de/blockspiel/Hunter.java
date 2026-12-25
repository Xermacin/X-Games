package de.blockspiel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

// Der Schattenjäger: 4 Blöcke groß, rot umrandet, verfolgt eine Zeit lang.
// Beim ersten Mal kommt stattdessen ein goldener und schenkt das Schattenschwert.
final class Hunter {
    static volatile int gifts;   // der Client startet bei jeder Erhöhung die Szene

    private static final class Chase {
        final Mob mob;
        final ServerPlayer player;
        int left;
        int hits;

        Chase(Mob mob, ServerPlayer player, int left) {
            this.mob = mob;
            this.player = player;
            this.left = left;
        }
    }

    private final List<Chase> chases = new ArrayList<>();
    private Mob golden;
    private ServerPlayer chosen;
    private int scene;   // Restzeit der Szene

    void appear(MinecraftServer server, int seconds) {
        Path flag = server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-sword.txt");
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!Files.exists(flag) && golden == null) {
                gift(server, player);
                try {
                    Files.writeString(flag, "ja");
                } catch (java.io.IOException e) {
                    e.printStackTrace();
                }
                return;
            }
            Mob mob = spawn(server, player, "red", "~6 ~1 ~");
            if (mob == null) continue;
            chases.add(new Chase(mob, player, seconds * 20));
            if (!player.getInventory().hasAnyMatching(Hunter::isSword)) giveSword(server, player);
            say(player, "Der Schattenjäger verfolgt dich für " + seconds + " Sekunden!");
        }
    }

    private void gift(MinecraftServer server, ServerPlayer player) {
        golden = spawn(server, player, "gold", "^ ^ ^6");
        if (golden == null) return;
        run(server, "data merge entity " + golden.getStringUUID() + " {NoAI:1b}");
        run(server, "execute as " + player.getStringUUID() + " at @s run tp @s ~ ~ ~ facing entity "
                + golden.getStringUUID() + " eyes");
        chosen = player;
        scene = 14 * 20;
        gifts++;
    }

    private Mob spawn(MinecraftServer server, ServerPlayer player, String color, String where) {
        ServerLevel level = (ServerLevel) player.level();
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("zombie"))
                .create(level, EntitySpawnReason.TRIGGERED);
        if (!(entity instanceof Mob mob)) return null;
        mob.setPos(player.getX(), player.getY(), player.getZ());
        level.addFreshEntity(mob);
        String id = mob.getStringUUID();
        run(server, "execute at " + player.getStringUUID() + " rotated ~ 0 run tp " + id + " " + where);
        run(server, "attribute " + id + " minecraft:scale base set 2.05");   // 4 Blöcke
        run(server, "attribute " + id + " minecraft:follow_range base set 128");
        run(server, "effect give " + id + " minecraft:fire_resistance infinite 0 true");
        run(server, "data merge entity " + id + " {Glowing:1b,PersistenceRequired:1b}");
        String team = "bv_" + color;
        run(server, "team add " + team);
        run(server, "team modify " + team + " color " + color);
        run(server, "team join " + team + " " + id);
        return mob;
    }

    void tick(MinecraftServer server, boolean running) {
        if (!Blockspiel.voidActive) {
            clear();
            return;
        }
        if (scene > 0 && --scene == 0) {
            giveSword(server, chosen);
            say(chosen, "Du hast das Schattenschwert erhalten.");
            golden.discard();
            golden = null;
        }
        if (!running) return;
        chases.removeIf(chase -> {
            if (!chase.mob.isAlive()) return true;
            if (--chase.left <= 0) {
                chase.mob.discard();
                say(chase.player, "Du bist dem Schattenjäger entkommen.");
                return true;
            }
            if (chase.left % 10 == 0 && chase.player.isAlive() && chase.mob.level() == chase.player.level()) {
                // Hängt er fest oder ist zu weit weg, taucht er wieder näher auf.
                if (chase.mob.distanceToSqr(chase.player) > 24 * 24)
                    chase.mob.setPos(chase.player.getX() + 8, chase.player.getY(), chase.player.getZ());
                chase.mob.setTarget(chase.player);
                chase.mob.getNavigation().moveTo(chase.player, 1.2);
            }
            return false;
        });
    }

    // false = kein Schaden.
    boolean allowDamage(LivingEntity target, DamageSource source) {
        if (target == golden || (scene > 0 && target == chosen)) return false;
        for (Chase chase : chases) {
            if (chase.mob != target) continue;
            if (source.getEntity() instanceof ServerPlayer player && isSword(player.getMainHandItem())) {
                if (++chase.hits >= 3) {
                    chase.mob.discard();
                    say(player, "Du hast den Schattenjäger aufgehalten!");
                } else {
                    say(player, "Treffer " + chase.hits + " von 3!");
                }
            }
            return false;   // nur das Schattenschwert kann ihn aufhalten
        }
        return true;
    }

    private static boolean isSword(ItemStack stack) {
        return Identifier.parse("blockspiel:shadow_sword").equals(stack.get(DataComponents.ITEM_MODEL));
    }

    private void giveSword(MinecraftServer server, ServerPlayer player) {
        run(server, "give " + player.getStringUUID() + " minecraft:netherite_sword["
                + "item_model=\"blockspiel:shadow_sword\",custom_name=\"Schattenschwert\","
                + "enchantment_glint_override=true,unbreakable={}]");
    }

    void clear() {
        chases.forEach(c -> c.mob.discard());
        chases.clear();
        if (golden != null) golden.discard();
        golden = null;
        scene = 0;
    }

    private static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
