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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

    private final List<VoidBody> skins = new ArrayList<>();
    private final List<Chase> chases = new ArrayList<>();
    private ServerPlayer chosen;
    private int scene;   // Restzeit der Szene

    void appear(MinecraftServer server, int seconds) {
        Path flag = server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-sword.txt");
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!Files.exists(flag)) {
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
            say(player, "Der Voidfresser verfolgt dich für " + seconds + " Sekunden!");
        }
    }

    // Die Szene läuft komplett auf dem Bildschirm, so sieht man sie auch im Dunkeln.
    private void gift(MinecraftServer server, ServerPlayer player) {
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
        run(server, "data merge entity " + id + " {PersistenceRequired:1b,Silent:1b,IsBaby:0b,CustomName:'Voidfresser'}");
        run(server, "effect give " + id + " minecraft:invisibility infinite 0 true");
        run(server, "item replace entity " + id + " weapon.mainhand with minecraft:air");
        skins.add(new VoidBody(server, mob));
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
        }
        // Wer die Szene schon gesehen hat, bekommt ein fehlendes Schwert nach.
        if (scene == 0 && server.getTickCount() % 100 == 0 && Files.exists(
                server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-sword.txt"))) {
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                if (player.isAlive() && !player.getInventory().hasAnyMatching(Hunter::isSword)
                        && !isSword(player.containerMenu.getCarried())) giveSword(server, player);
        }
        skins.removeIf(skin -> {
            if (skin.alive()) {
                skin.update();
                return false;
            }
            skin.remove();
            return true;
        });
        if (!running) return;
        chases.removeIf(chase -> {
            if (!chase.mob.isAlive()) return true;
            if (--chase.left <= 0) {
                chase.mob.discard();
                say(chase.player, "Du bist dem Voidfresser entkommen.");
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
        if (scene > 0 && target == chosen) return false;
        for (Chase chase : chases) {
            if (chase.mob != target) continue;
            if (source.getEntity() instanceof ServerPlayer player && isSword(player.getMainHandItem())) {
                if (++chase.hits >= 3) {
                    chase.mob.discard();
                    say(player, "Du hast den Voidfresser aufgehalten!");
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
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        sword.set(DataComponents.ITEM_MODEL, Identifier.parse("blockspiel:shadow_sword"));
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Schattenschwert"));
        sword.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        if (!player.getInventory().add(sword))   // Inventar voll: vor die Füße
            player.level().addFreshEntity(new ItemEntity(player.level(),
                    player.getX(), player.getY(), player.getZ(), sword));
    }

    void clear() {
        chases.forEach(c -> c.mob.discard());
        chases.clear();
        skins.forEach(VoidBody::remove);
        skins.clear();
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
