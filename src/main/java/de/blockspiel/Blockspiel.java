package de.blockspiel;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.HashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

public class Blockspiel implements ModInitializer {
    private int interval = 10 * 60 * 20;              // Wechselzeit in Ticks
    private int range;                                // 0 = alle Blöcke
    private boolean ultra;                            // Blöcke sammeln sich an
    private final List<Target> older = new ArrayList<>();
    static volatile boolean started;                 // läuft oder pausiert
    private static final int RADIUS = 8;              // Chunks um den Spieler

    private final Random random = new Random();
    private final VoidFx voidFx = new VoidFx();
    private final Stalker stalker = new Stalker();
    private final Digital digital = new Digital();
    private final Set<Block> banned = new LinkedHashSet<>();
    private boolean running;
    private boolean paused;
    private int ticksLeft;
    private int sweep;
    private Target current;  // das Geheimnis: ein Block oder eine Gruppe seltener Blöcke
    private Target previous;
    private Target lost;

    private record Target(String name, Set<Block> blocks) {}

    // Für das Menü (Einzelspieler / LAN-Host).
    static final List<String> history = new CopyOnWriteArrayList<>();
    static volatile int popups;

    // Ereignis: Spiel stoppt, zwei verdeckte Optionen.
    static volatile int taskPopups;
    static volatile boolean taskOpen;
    static volatile int dicePopups;
    static volatile String diceResult = "";
    static volatile int diceChance;
    private static final int[] DICE = {10, 25, 40, 50, 60, 75, 90};
    private int eventEvery = 7 * 60 * 20;
    private int untilEvent = eventEvery;
    private boolean diceUsed;             // beim ersten Würfeln passiert nichts
    private UUID culprit;                 // Spieler mit der laufenden Aufgabe
    private int taskLeft;
    private int mobTicks;                 // Strafe: Extra-Monster
    private Task task;
    private int startCount;

    // type: "erfolg", "item" oder "mob"
    private record Task(String type, String id, int amount, int minutes, String text) {}

    private static final List<Task> TASKS = List.of(
            new Task("erfolg", "story/smelt_iron", 1, 5, "Erfolg: Eisen schmelzen"),
            new Task("erfolg", "story/iron_tools", 1, 6, "Erfolg: Eisenspitzhacke"),
            new Task("erfolg", "husbandry/plant_seed", 1, 3, "Erfolg: Saat pflanzen"),
            new Task("erfolg", "husbandry/breed_an_animal", 1, 5, "Erfolg: Tiere züchten"),
            new Task("erfolg", "adventure/trade", 1, 8, "Erfolg: Mit Dorfbewohner handeln"),
            new Task("item", "torch", 16, 4, "Crafte 16 Fackeln"),
            new Task("item", "bread", 3, 5, "Crafte 3 Brote"),
            new Task("item", "bucket", 1, 6, "Crafte einen Eimer"),
            new Task("item", "shield", 1, 5, "Crafte ein Schild"),
            new Task("item", "arrow", 8, 6, "Crafte 8 Pfeile"),
            new Task("mob", "cow", 1, 3, "Finde eine Kuh"),
            new Task("mob", "sheep", 1, 3, "Finde ein Schaf"),
            new Task("mob", "creeper", 1, 4, "Finde einen Creeper"),
            new Task("mob", "witch", 1, 8, "Finde eine Hexe"),
            new Task("mob", "villager", 1, 8, "Finde einen Dorfbewohner"));

    private static final List<String> REWARDS = List.of(
            "iron_sword", "diamond_sword", "netherite_sword", "iron_pickaxe",
            "diamond_pickaxe", "diamond_chestplate", "netherite_chestplate");

    // Blockrun: den angesagten Block rechtzeitig craften.
    private boolean runMode;
    private Block runBlock;
    private boolean runDone;
    private final Map<UUID, Integer> crafted = new HashMap<>();
    private final Set<Integer> locked = new LinkedHashSet<>();   // gesperrte Slots (0-35, ohne Rüstung)

    // Blockvoid: in 3 Minuten den geheimen Block berühren.
    private boolean voidMode;
    private Block voidBlock;
    private final Set<Block> found = new LinkedHashSet<>();

    public static volatile boolean voidActive;
    static volatile int voidVersion;
    static volatile int shardCount;            // Inhalt des Splitter-Slots
    static volatile boolean igniteRequest;
    public static volatile long scanStart;    // Zeitpunkt der Lichtwelle, 0 = keine
    private final Shards shards = new Shards();
    public static volatile int revealRadius;   // Horn: so weit sind die Mobs sichtbar, 0 = aus
    public static volatile boolean fog;        // ganz leichter Nebel
    // Farbzonen der aktuellen Dimension: x, y, z, Radius.
    static volatile List<int[]> colorZones = List.of();
    private final List<int[]> zones = new ArrayList<>();   // x, y, z, Radius, Dimension
    private int shownZone;
    private int choices = 10;             // so viele Blöcke sind rot umrandet
    private final List<BlockPos> marks = new ArrayList<>();
    private BlockPos voidPos;              // nur dieser umrandete Block zählt
    private int streak;                   // Funde hintereinander
    private int jokers;
    static final Set<String> revealed = new java.util.concurrent.CopyOnWriteArraySet<>();

    // Nur craftbare Blöcke. Werkbank, Bretter und Ofen fehlen absichtlich.
    private static final List<String> RUN_BLOCKS = List.of(
            "torch", "ladder", "chest", "composter", "barrel", "oak_fence", "oak_door", "oak_stairs",
            "oak_slab", "oak_trapdoor", "cobblestone_stairs", "cobblestone_wall", "sandstone",
            "white_wool", "white_bed", "white_carpet", "lantern", "campfire", "bookshelf", "lectern",
            "loom", "smithing_table", "fletching_table", "cartography_table", "grindstone",
            "stonecutter", "blast_furnace", "smoker", "hopper", "rail", "tnt", "note_block",
            "jukebox", "piston", "lever", "hay_block", "scaffolding", "flower_pot", "iron_bars");

    @Override
    public void onInitialize() {
        DigiContent.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) ->
                dispatcher.register(Commands.literal("blockspiel")
                        .executes(ctx -> {
                            start(ctx.getSource().getServer());
                            return 1;
                        })
                        .then(Commands.literal("run")
                                .then(Commands.literal("einfach").executes(ctx -> chooseRun(ctx.getSource().getServer(), 10)))
                                .then(Commands.literal("mittel").executes(ctx -> chooseRun(ctx.getSource().getServer(), 7)))
                                .then(Commands.literal("schwer").executes(ctx -> chooseRun(ctx.getSource().getServer(), 5)))
                                .then(Commands.literal("ultra").executes(ctx -> chooseRun(ctx.getSource().getServer(), 3))))
                        .then(Commands.literal("void")
                                .then(Commands.literal("einfach").executes(ctx -> chooseVoid(ctx.getSource().getServer(), 5)))
                                .then(Commands.literal("mittel").executes(ctx -> chooseVoid(ctx.getSource().getServer(), 10)))
                                .then(Commands.literal("schwer").executes(ctx -> chooseVoid(ctx.getSource().getServer(), 15)))
                                .then(Commands.literal("ultra").executes(ctx -> chooseVoid(ctx.getSource().getServer(), 20))))
                        .then(Commands.literal("hunt")
                                .then(Commands.literal("einfach").executes(ctx -> chooseHunt(ctx.getSource().getServer(), 0)))
                                .then(Commands.literal("mittel").executes(ctx -> chooseHunt(ctx.getSource().getServer(), 1)))
                                .then(Commands.literal("schwer").executes(ctx -> chooseHunt(ctx.getSource().getServer(), 2))))
                        .then(Commands.literal("digi")
                                .then(Commands.literal("einfach").executes(ctx -> chooseDigi(ctx.getSource().getServer(), 0)))
                                .then(Commands.literal("mittel").executes(ctx -> chooseDigi(ctx.getSource().getServer(), 1)))
                                .then(Commands.literal("schwer").executes(ctx -> chooseDigi(ctx.getSource().getServer(), 2))))
                        .then(Commands.literal("joker").executes(ctx -> useJoker(ctx.getSource().getServer())))
                        .then(Commands.literal("kurz").executes(ctx -> shorten()))
                        .then(Commands.literal("aufgabe").executes(ctx -> answer(ctx.getSource().getServer(), true)))
                        .then(Commands.literal("wuerfel").executes(ctx -> answer(ctx.getSource().getServer(), false)))
                        .then(Commands.literal("einfach").executes(ctx -> choose(ctx.getSource().getServer(), 10, 0, false, 7)))
                        .then(Commands.literal("mittel").executes(ctx -> choose(ctx.getSource().getServer(), 7, 16 * 16, false, 10)))
                        .then(Commands.literal("schwer").executes(ctx -> choose(ctx.getSource().getServer(), 5, 11 * 16, false, 15)))
                        .then(Commands.literal("ultra").executes(ctx -> choose(ctx.getSource().getServer(), 3, 11 * 16, true, 20)))));
        ServerLifecycleEvents.SERVER_STARTED.register(this::load);
        ServerLifecycleEvents.SERVER_STARTED.register(stalker::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(stalker::save);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> stalker.allowDamage(entity, source));
        ServerLifecycleEvents.SERVER_STARTED.register(digital::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(digital::save);
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, entity) -> {
            if (world instanceof ServerLevel serverLevel) digital.broke(serverLevel.getServer(), player, pos, state);
        });
        ServerTickEvents.END_SERVER_TICK.register(this::safeTick);
        // Im Nether kann einem kein Mob etwas tun.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(voidActive
                && entity instanceof net.minecraft.world.entity.player.Player
                && entity.level().dimension() == net.minecraft.world.level.Level.NETHER
                && source.getEntity() instanceof net.minecraft.world.entity.Mob));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            voidFx.clear();
        });
    }

    // Schwierigkeit zählt nur beim ersten Start.
    private int choose(MinecraftServer server, int minutes, int radius, boolean isUltra, int eventMinutes) {
        if (!running && !paused) {
            interval = minutes * 60 * 20;
            range = radius;
            ultra = isUltra;
            eventEvery = untilEvent = eventMinutes * 60 * 20;
            start(server);
        }
        return 1;
    }

    // Option 3: nur die nächste Wartezeit wird halbiert.
    private int shorten() {
        if (!taskOpen) return 0;
        taskOpen = false;
        untilEvent = Math.min(untilEvent, eventEvery / 2);
        return 1;
    }

    private int answer(MinecraftServer server, boolean wantsTask) {
        if (!taskOpen) return 0;
        taskOpen = false;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return 0;
        ServerPlayer player = players.get(0);   // Host
        if (!wantsTask) {
            roll(server, player);
            return 1;
        }
        List<Task> possible = new ArrayList<>(TASKS);
        possible.removeIf(t -> t.type().equals("erfolg") && achieved(server, player, t.id())
                || t.type().equals("item") && banned.stream().anyMatch(b -> b.asItem() == item(t.id())));
        task = possible.get(random.nextInt(possible.size()));
        culprit = player.getUUID();
        if (task.type().equals("item")) startCount = count(player, item(task.id()));
        // Schwer: 75 % der Zeit, Ultra Hard: 50 %.
        int percent = minutes() == 3 ? 50 : minutes() == 5 ? 75 : 100;
        taskLeft = task.minutes() * 60 * 20 * percent / 100;
        int seconds = taskLeft / 20;
        say(server, "Aufgabe: " + task.text() + " in " + String.format("%d:%02d", seconds / 60, seconds % 60) + " Minuten");
        return 1;
    }

    private Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    private boolean achieved(MinecraftServer server, ServerPlayer player, String id) {
        var holder = server.getAdvancements().get(Identifier.parse(id));
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    private boolean done(MinecraftServer server, ServerPlayer player) {
        if (task.type().equals("erfolg")) return achieved(server, player, task.id());
        if (task.type().equals("item")) return count(player, item(task.id())) - startCount >= task.amount();
        return !player.level().getEntities(player, player.getBoundingBox().inflate(8),
                e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(task.id())).isEmpty();
    }

    private void tickEvent(MinecraftServer server) {
        if (mobTicks > 0 && --mobTicks % (15 * 20) == 0) {
            String[] mobs = {"zombie", "skeleton", "spider", "creeper"};
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                run(server, "execute at " + player.getStringUUID() + " run summon "
                        + mobs[random.nextInt(mobs.length)] + " ~8 ~1 ~");
        }
        if (taskLeft > 0) {
            ServerPlayer player = server.getPlayerList().getPlayer(culprit);
            if (player == null) return;
            if (done(server, player)) {
                taskLeft = 0;
                reward(server, player);
            } else if (--taskLeft == 0) {
                say(server, "Aufgabe nicht geschafft!");
                loseHeart(server, player);
                roll(server, player);
            }
        } else if (--untilEvent <= 0) {
            untilEvent = eventEvery;
            taskOpen = true;
            taskPopups++;
        }
    }

    // Genau eine Belohnung, zur Hälfte verzaubert.
    private void reward(MinecraftServer server, ServerPlayer player) {
        String id = REWARDS.get(random.nextInt(REWARDS.size()));
        String enchant = id.endsWith("sword") ? "sharpness" : id.endsWith("pickaxe") ? "efficiency" : "protection";
        String extra = !ultra && random.nextBoolean() ? "[enchantments={\"minecraft:" + enchant + "\":3}]" : "";
        run(server, "give " + player.getStringUUID() + " minecraft:" + id + extra);
        say(server, "Aufgabe geschafft! Du bekommst eine Belohnung.");
    }

    // Modus anhand der Wechselzeit: 10, 7, 5 oder 3 Minuten.
    private int minutes() {
        return interval / (60 * 20);
    }

    // Dauerhaft Herzen verlieren (2 Lebenspunkte = 1 Herz).
    private void loseHeart(MinecraftServer server, ServerPlayer player) {
        int mode = minutes();
        if (mode == 10) return;                              // Einfach: keine Herzstrafe
        int floor = mode == 7 ? 10 : mode == 5 ? 6 : 2;      // 5, 3 oder 1 Herz
        int loss = mode == 3 ? 2 : 1;                        // Ultra: 1 Herz, sonst ein halbes
        int now = Math.round(player.getMaxHealth());
        if (now <= floor) return;
        run(server, "attribute " + player.getStringUUID() + " minecraft:max_health base set "
                + Math.max(floor, now - loss));
        say(server, "Du verlierst dauerhaft " + (loss == 2 ? "ein Herz!" : "ein halbes Herz!"));
    }

    private void roll(MinecraftServer server, ServerPlayer player) {
        diceChance = DICE[random.nextInt(DICE.length)];
        boolean hit = diceUsed && random.nextInt(100) < diceChance;
        diceResult = "Glück gehabt, nichts passiert!";
        if (hit) {
            diceResult = badThing(server, player);
        }
        diceUsed = true;
        dicePopups++;
        write(diceFile(server), List.of("benutzt"));
    }

    private String badThing(MinecraftServer server, ServerPlayer player) {
        String id = player.getStringUUID();
        String at = "execute at " + id + " run ";
        switch (random.nextInt(12)) {
            case 0 -> {
                player.getInventory().clearContent();
                player.inventoryMenu.getCraftSlots().clearContent();
                player.containerMenu.setCarried(ItemStack.EMPTY);
                return "Dein Inventar ist weg!";
            }
            case 1 -> {
                mobTicks = 5 * 60 * 20;
                return "5 Minuten lang extra Monster!";
            }
            case 2 -> {
                effect(server, id, "slowness", 180, 1);
                effect(server, id, "mining_fatigue", 180, 1);
                return "Du bist 3 Minuten lahm!";
            }
            case 3 -> {
                effect(server, id, "levitation", 6, 1);
                return "Du fliegst hoch!";
            }
            case 4 -> {
                // Im Nether unter dem Dach bleiben.
                String under = player.level().dimension() == Level.NETHER ? "under 100 " : "";
                run(server, at + "spreadplayers ~ ~ 0 500 " + under + "false " + id);
                return "Weg teleportiert!";
            }
            case 5 -> {
                effect(server, id, "blindness", 30, 0);
                return "Du bist blind!";
            }
            case 6 -> {
                effect(server, id, "hunger", 60, 9);
                return "Riesiger Hunger!";
            }
            case 7 -> {
                effect(server, id, "poison", 20, 0);
                return "Vergiftet!";
            }
            case 8 -> {
                effect(server, id, "nausea", 30, 0);
                return "Dir ist schwindelig!";
            }
            case 9 -> {
                run(server, at + "summon lightning_bolt ~ ~ ~");
                return "Blitzschlag!";
            }
            case 10 -> {
                run(server, at + "summon tnt ~ ~1 ~ {fuse:80}");
                return "TNT! Lauf!";
            }
            default -> {
                for (int i = 0; i < 6; i++) run(server, at + "summon silverfish ~ ~ ~");
                return "Silberfische!";
            }
        }
    }

    private void effect(MinecraftServer server, String id, String name, int seconds, int level) {
        run(server, "effect give " + id + " minecraft:" + name + " " + seconds + " " + level);
    }

    private void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private Path diceFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-wuerfel.txt");
    }

    private int count(ServerPlayer player, Item item) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() == item) total += stack.getCount();
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (carried.getItem() == item) total += carried.getCount();
        return total;
    }

    // Gesperrte Blöcke auch aus Inventar, Crafting-Feld und Mauszeiger löschen.
    private void removeBannedItems(MinecraftServer server) {
        Set<Item> items = new HashSet<>();
        for (Block block : banned) {
            Item item = block.asItem();
            items.add(item);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            clear(player.getInventory(), items);
            clear(player.inventoryMenu.getCraftSlots(), items);
            if (items.contains(player.containerMenu.getCarried().getItem()))
                player.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    private void clear(Container container, Set<Item> items) {
        for (int i = 0; i < container.getContainerSize(); i++)
            if (items.contains(container.getItem(i).getItem())) container.setItem(i, ItemStack.EMPTY);
    }

    private int chooseDigi(MinecraftServer server, int level) {
        if (!running && !paused && !stalker.active() && !digital.active()) digital.start(server, level);
        return 1;
    }

    private int chooseHunt(MinecraftServer server, int level) {
        if (!running && !paused && !stalker.active() && !digital.active()) stalker.start(server, level);
        return 1;
    }

    private int chooseRun(MinecraftServer server, int minutes) {
        if (!running && !paused) {
            runMode = true;
            interval = minutes * 60 * 20;
            range = 0;
            ultra = false;
            start(server);
        }
        return 1;
    }

    private int chooseVoid(MinecraftServer server, int count) {
        if (!running && !paused) {
            choices = count;
            voidMode = true;
            runMode = false;
            interval = 3 * 60 * 20;
            range = 8 * 16;
            ultra = false;
            start(server);
            revealed.clear();
            for (Block block : found) revealed.add(BuiltInRegistries.BLOCK.getKey(block).getPath());
            voidActive = true;
            publishZones(server);
            run(server, "give @a minecraft:goat_horn");
            run(server, "give @a minecraft:torch 2");
        }
        return 1;
    }

    // Sucht in der Nähe verschiedene sichtbare Blöcke, einer davon ist der geheime.
    private void nextVoidBlock(MinecraftServer server) {
        ticksLeft = interval;
        marks.clear();
        voidBlock = null;
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        ServerPlayer player = players.get(0);
        ServerLevel level = (ServerLevel) player.level();
        currentZone = zone(server);
        Set<Block> underFeet = touched(server);
        Map<Block, List<BlockPos>> spots = new HashMap<>();
        BlockPos center = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-20, -8, -20), center.offset(20, 8, 20))) {
            Block block = level.getBlockState(pos).getBlock();
            String n = BuiltInRegistries.BLOCK.getKey(block).getPath();
            if (block.defaultBlockState().isAir() || EXCLUDED.contains(n) || !fits(n)) continue;
            if (banned.contains(block) || found.contains(block) || underFeet.contains(block)) continue;
            if (pos.distSqr(center) < 10 * 10) continue;
            // Nur Blöcke mit Luft daneben, sonst sieht man die Umrandung nicht.
            if (!level.getBlockState(pos.above()).isAir() && !level.getBlockState(pos.north()).isAir()
                    && !level.getBlockState(pos.south()).isAir() && !level.getBlockState(pos.east()).isAir()
                    && !level.getBlockState(pos.west()).isAir()) continue;
            spots.computeIfAbsent(block, k -> new ArrayList<>()).add(pos.immutable());
        }
        List<Block> types = new ArrayList<>(spots.keySet());
        Collections.shuffle(types, random);
        types = types.subList(0, Math.min(choices, types.size()));
        if (types.isEmpty()) return;
        for (Block block : types) {
            List<BlockPos> list = spots.get(block);
            marks.add(list.get(random.nextInt(list.size())));
        }
        int chosen = random.nextInt(types.size());
        voidBlock = types.get(chosen);
        voidPos = marks.get(chosen);
        int rarity = tier(voidBlock);   // 2, 3 oder 4 Minuten
        ticksLeft = (rarity == 0 ? 2 : rarity == 1 ? 3 : 4) * 60 * 20;
    }

    // Leuchtende türkise Umrandung: alle 12 Kanten (auch im Dunkeln sichtbar).
    private void outline(ServerLevel level, BlockPos p) {
        for (double t = 0; t <= 1; t += 0.5)
            for (int a = 0; a <= 1; a++)
                for (int b = 0; b <= 1; b++) {
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + t, p.getY() + a, p.getZ() + b, 1, 0, 0, 0, 0);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + a, p.getY() + t, p.getZ() + b, 1, 0, 0, 0, 0);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + a, p.getY() + b, p.getZ() + t, 1, 0, 0, 0, 0);
                }
    }

    private int useJoker(MinecraftServer server) {
        if (!voidMode || !running || jokers <= 0) return 0;
        jokers--;
        say(server, "Joker benutzt: Block übersprungen.");
        nextVoidBlock(server);
        return 1;
    }

    private void publishZones(MinecraftServer server) {
        shownZone = zone(server);
        colorZones = zones.stream().filter(z -> z[4] == shownZone).toList();
        voidVersion++;
    }

    private Path zoneFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-zones.txt");
    }

    private void tickVoid(MinecraftServer server) {
        if (zone(server) != shownZone) publishZones(server);
        shards.tick(server);
        if (voidBlock != null && server.getTickCount() % 40 == 0) {
            // Zu weit weg: neue Umrandungen in der Nähe, die Zeit läuft weiter.
            boolean close = server.getPlayerList().getPlayers().stream()
                    .anyMatch(p -> marks.stream().anyMatch(m -> p.blockPosition().distSqr(m) < 40 * 40));
            if (!close) {
                int left = ticksLeft;
                nextVoidBlock(server);
                ticksLeft = left;
            }
        }
        if (voidBlock != null && server.getTickCount() % 20 == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                for (BlockPos mark : marks) outline((ServerLevel) player.level(), mark);
        }
        if (voidBlock == null) {
            if (server.getTickCount() % 100 == 0) nextVoidBlock(server);
            return;
        }
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        if (!online.isEmpty() && ((ServerLevel) online.get(0).level()).getBlockState(voidPos).getBlock() != voidBlock) {
            int left = ticksLeft;
            nextVoidBlock(server);
            ticksLeft = left;
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            AABB box = player.getBoundingBox().inflate(0.05);
            // Falscher umrandeter Block: 30 Sekunden weg.
            for (BlockPos mark : new ArrayList<>(marks)) {
                if (mark.equals(voidPos) || !box.intersects(new AABB(mark))) continue;
                marks.remove(mark);
                ticksLeft = Math.max(1, ticksLeft - 30 * 20);
                say(server, "Falscher Block! -30 Sekunden");
            }
            if (!box.intersects(new AABB(voidPos))) continue;
            found.add(voidBlock);
            revealed.add(BuiltInRegistries.BLOCK.getKey(voidBlock).getPath());
            // Je seltener der Block und je schwerer, desto größer der Kreis: 10 bis 60 Blöcke.
            int radius = 10 * (1 + tier(voidBlock) + Math.max(0, choices / 5 - 1));
            zones.add(new int[] {voidPos.getX(), voidPos.getY(), voidPos.getZ(), radius, zone(server)});
            write(zoneFile(server), zones.stream()
                    .map(z -> z[0] + " " + z[1] + " " + z[2] + " " + z[3] + " " + z[4]).toList());
            publishZones(server);
            write(voidFile(server), found.stream()
                    .map(b -> BuiltInRegistries.BLOCK.getKey(b).toString()).toList());
            say(server, "Gefunden: " + voidBlock.getName().getString()
                    + "! Farbe im Umkreis von " + radius + " Blöcken ist zurück.");
            if (++streak % 3 == 0) {
                jokers++;
                say(server, "Joker erhalten! Taste J überspringt einen Block.");
            }
            nextVoidBlock(server);
            return;
        }
        if (--ticksLeft <= 0) {
            say(server, "Nicht gefunden! Gelöscht: " + voidBlock.getName().getString());
            history.add(voidBlock.getName().getString());
            write(historyFile(server), history);
            banned.add(voidBlock);
            save(server);
            streak = 0;
            nextVoidBlock(server);
            return;
        }
        if (ticksLeft % 20 == 0) {
            int s = ticksLeft / 20;
            String text = String.format("%02d:%02d | Gefunden: %d | Joker: %d", s / 60, s % 60, found.size(), jokers);
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                player.sendOverlayMessage(Component.literal(text));
        }
    }

    private Path voidFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-void.txt");
    }

    private void nextRunBlock(MinecraftServer server) {
        ticksLeft = interval;
        runDone = false;
        crafted.clear();
        List<Block> possible = new ArrayList<>();
        for (String id : RUN_BLOCKS) {
            Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
            if (!banned.contains(block) && block != runBlock) possible.add(block);
        }
        runBlock = possible.isEmpty() ? null : possible.get(random.nextInt(possible.size()));
        if (runBlock == null) return;
        String path = BuiltInRegistries.BLOCK.getKey(runBlock).getPath();
        ticksLeft = interval * craftPercent(path) / 100;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            crafted.put(player.getUUID(), craftCount(player));
        say(server, "Crafte: " + runBlock.getName().getString());
    }

    // 100 % = Holz und Stein, 150 % = Eisen, Wolle, Ofen-Zutaten, 200 % = Redstone, Diamant, Nether.
    private static int craftPercent(String n) {
        if (n.matches("jukebox|piston|note_block|tnt|hopper|bookshelf|lectern")) return 200;
        if (n.matches("white_.*|lantern|campfire|smithing_table|stonecutter|blast_furnace|smoker|rail"
                + "|iron_bars|flower_pot|grindstone|loom|cartography_table|fletching_table|hay_block")) return 150;
        return 100;
    }

    private int craftCount(ServerPlayer player) {
        return player.getStats().getValue(Stats.ITEM_CRAFTED.get(runBlock.asItem()));
    }

    private void tickRun(MinecraftServer server) {
        if (runBlock == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (runDone) break;
            int now = craftCount(player);
            if (now > crafted.computeIfAbsent(player.getUUID(), id -> now)) {
                runDone = true;
                say(server, "Geschafft!");
            }
        }
        if (--ticksLeft <= 0) {
            String name = runBlock.getName().getString();
            history.add(name);
            write(historyFile(server), history);
            if (!runDone) failRun(server);
            nextRunBlock(server);
            return;
        }
        if (ticksLeft % 20 == 0) {
            int s = ticksLeft / 20;
            String text = String.format("%02d:%02d | ", s / 60, s % 60)
                    + (runDone ? "Geschafft" : "Crafte: " + runBlock.getName().getString());
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                player.sendOverlayMessage(Component.literal(text));
        }
    }

    // Block löschen, Slot sperren, in Hard und Ultra Hard ein halbes Herz weg.
    private void failRun(MinecraftServer server) {
        say(server, "Nicht geschafft! " + runBlock.getName().getString() + " wird gelöscht.");
        banned.add(runBlock);
        save(server);
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < 36; i++) if (!locked.contains(i)) free.add(i);
        if (free.size() > 1) {
            locked.add(free.get(random.nextInt(free.size())));
            write(lockFile(server), locked.stream().map(String::valueOf).toList());
        }
        int mode = minutes();
        if (mode > 5) return;
        int floor = mode == 5 ? 6 : 2;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            int now = Math.round(player.getMaxHealth());
            if (now > floor) run(server, "attribute " + player.getStringUUID()
                    + " minecraft:max_health base set " + (now - 1));
        }
    }

    // Gesperrte Slots sind mit einem Buch der Erkenntnis belegt (kann man nicht platzieren).
    private void keepLocks(MinecraftServer server) {
        Item blocker = item("knowledge_book");
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            var inventory = player.getInventory();
            if (player.containerMenu.getCarried().getItem() == blocker)
                player.containerMenu.setCarried(ItemStack.EMPTY);
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (!locked.contains(i)) {
                    if (stack.getItem() == blocker) inventory.setItem(i, ItemStack.EMPTY);
                } else if (stack.getItem() != blocker || stack.getCount() != 1) {
                    ItemStack old = stack.copy();
                    inventory.setItem(i, new ItemStack(blocker));
                    if (!old.isEmpty() && old.getItem() != blocker) {
                        inventory.add(old);
                        if (!old.isEmpty())
                            player.level().addFreshEntity(new ItemEntity(player.level(),
                                    player.getX(), player.getY(), player.getZ(), old));
                    }
                }
            }
        }
    }

    private Path lockFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-slots.txt");
    }

    // K: starten -> pausieren -> weiter
    private void start(MinecraftServer server) {
        if (digital.active()) {
            digital.toggle(server);
            return;
        }
        if (stalker.active()) {
            stalker.togglePause(server);
            return;
        }
        if (running) {
            running = false;
            paused = true;
            say(server, "Game paused");
            return;
        }
        if (!paused) {
            previous = null;
            ticksLeft = interval;
            current = runMode || voidMode ? null : pick(server);
            if (runMode) nextRunBlock(server);
            if (voidMode) nextVoidBlock(server);
        }
        running = true;
        paused = false;
        started = true;
        say(server, "Game started");
    }

    // Technische Blöcke, die nicht normal in der Welt vorkommen, plus Endportal und Spawner.
    private static final Set<String> EXCLUDED = Set.of(
            "dragon_egg", "end_portal", "end_portal_frame", "end_gateway", "nether_portal", "spawner",
            "command_block", "chain_command_block", "repeating_command_block",
            "barrier", "light", "structure_block", "structure_void", "jigsaw",
            "test_block", "test_instance_block", "moving_piston", "piston_head",
            "petrified_oak_slab", "frosted_ice");

    // Seltene Blöcke werden zu Gruppen zusammengefasst.
    private static String group(String n) {
        if (n.startsWith("suspicious_")) return "Verdächtiger Sand / Kies";
        if (n.endsWith("diamond_ore")) return "Diamanterz";
        if (n.endsWith("emerald_ore")) return "Smaragderz";
        if (n.endsWith("gold_ore")) return "Golderz";
        if (n.endsWith("lapis_ore")) return "Lapiserz";
        if (n.startsWith("infested_")) return "Befallene Steine";
        if (n.contains("amethyst_bud") || n.equals("budding_amethyst") || n.equals("amethyst_cluster")) return "Amethystknospen";
        if (n.endsWith("_head") && !n.equals("piston_head") || n.endsWith("_skull")) return "Köpfe und Schädel";
        if (n.equals("sculk_sensor") || n.equals("sculk_shrieker") || n.equals("sculk_catalyst")) return "Seltener Sculk";
        if (n.equals("trial_spawner") || n.equals("vault")) return "Prüfungskammer-Blöcke";
        return null;
    }

    private int currentZone;   // 0 = Overworld, 1 = Nether, 2 = End

    private int zone(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level().dimension() == Level.NETHER) return 1;
            if (player.level().dimension() == Level.END) return 2;
            return 0;
        }
        return 0;
    }

    // Overworld: keine Nether- und End-Blöcke. Nether: auch Overworld. End: alle.
    private boolean fits(String n) {
        if (currentZone == 2) return true;
        boolean nether = n.matches(".*(nether|crimson|warped|blackstone|basalt|quartz).*|soul_(sand|soil|fire)"
                + "|glowstone|shroomlight|ancient_debris|(weeping|twisting)_vines.*");
        boolean end = n.matches(".*(end_stone|purpur|chorus|shulker).*|end_rod");
        // Nether: Nether- und Overworld-Blöcke. Overworld: nur Overworld-Blöcke.
        return !end && (currentZone == 1 || !nether);
    }

    private Target pick(MinecraftServer server) {
        currentZone = zone(server);
        Set<Block> near = range > 0 ? nearby(server) : null;
        Set<Block> underFeet = touched(server);
        // Gruppe -> Blockname -> Varianten
        Map<String, Map<String, Set<Block>>> targets = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            String n = id.getPath();
            if (!id.getNamespace().equals("minecraft") || block.defaultBlockState().isAir()) continue;
            if (!fits(n)) continue;
            if (EXCLUDED.contains(n) || n.endsWith("_concrete") || n.endsWith("_concrete_powder")) continue;
            if (near != null && !near.contains(block)) continue;
            if (underFeet.contains(block)) continue;
            if (older.stream().anyMatch(t -> t.blocks().contains(block))) continue;
            if (banned.contains(block) || previous != null && previous.blocks().contains(block)) continue;
            String name = block.getName().getString();
            String key = group(n) != null ? group(n) : name;
            // Gleichnamige Varianten (z. B. Wandfackel) zählen als ein Block.
            targets.computeIfAbsent(key, k -> new LinkedHashMap<>())
                    .computeIfAbsent(name, k -> new LinkedHashSet<>()).add(block);
        }
        if (targets.isEmpty()) return null;
        List<Map<String, Set<Block>>> groups = new ArrayList<>(targets.values());
        Map<String, Set<Block>> chosen = groups.get(random.nextInt(groups.size()));
        List<String> options = new ArrayList<>(chosen.keySet());
        String first = options.get(random.nextInt(options.size()));
        Set<Block> blocks = new LinkedHashSet<>(chosen.get(first));
        List<String> names = new ArrayList<>(List.of(first));

        // Häufig: 1 Block. Selten: 2-3. Ultra selten: immer 3.
        int tier = tier(blocks.iterator().next());
        int wanted = tier == 0 ? 1 : tier == 1 ? 2 + random.nextInt(2) : 3;
        List<Block> others = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            String n = BuiltInRegistries.BLOCK.getKey(block).getPath();
            if (!EXCLUDED.contains(n) && fits(n) && tier(block) == tier && !banned.contains(block) && !underFeet.contains(block)
                    && older.stream().noneMatch(t -> t.blocks().contains(block))) others.add(block);
        }
        Collections.shuffle(others, random);
        for (Block block : others) {
            if (names.size() >= wanted) break;
            String name = block.getName().getString();
            if (names.contains(name)) continue;
            names.add(name);
            blocks.add(block);
        }
        return new Target(String.join(", ", names), blocks);
    }

    // 0 = häufig, 1 = selten, 2 = ultra selten
    private static int tier(Block block) {
        String n = BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (n.matches(".*(emerald|diamond|netherite)_(ore|block)|ancient_debris|(wet_)?sponge|heavy_core|vault"
                + "|trial_spawner|sniffer_egg|beacon|conduit|budding_amethyst|suspicious_.*|.*(_head|_skull)")) return 2;
        // Nur diese sind häufig, alles andere (Blumen, Komposter, Kerzen ...) ist selten.
        if (n.matches("stone|deepslate|tuff|andesite|granite|diorite|grass_block|dirt|sand|sandstone|gravel|clay"
                + "|water|lava|bedrock|snow|ice|short_grass|tall_grass|fern|kelp(_plant)?|(tall_)?seagrass"
                + "|netherrack|basalt|blackstone|end_stone|(deepslate_)?(coal|iron|copper)_ore"
                + "|.*_log|.*_leaves|soul_sand|soul_soil|(crimson|warped)_stem|(nether|warped)_wart_block")) return 0;
        return 1;
    }

    // Blöcke im Umkreis der Spieler (nur geladene Chunks).
    private Set<Block> nearby(MinecraftServer server) {
        Set<Block> found = new HashSet<>();
        int chunks = range >> 4;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = (ServerLevel) player.level();
            int px = player.blockPosition().getX() >> 4;
            int pz = player.blockPosition().getZ() >> 4;
            for (int dx = -chunks; dx <= chunks; dx++)
                for (int dz = -chunks; dz <= chunks; dz++) {
                    if (dx * dx + dz * dz > chunks * chunks) continue;
                    LevelChunk chunk = level.getChunkSource().getChunkNow(px + dx, pz + dz);
                    if (chunk == null) continue;
                    for (LevelChunkSection section : chunk.getSections())
                        if (!section.hasOnlyAir())
                            section.getStates().getAll(state -> found.add(state.getBlock()));
                }
        }
        return found;
    }

    // Ein Fehler im Spiel soll Minecraft nicht abstürzen lassen.
    private void safeTick(MinecraftServer server) {
        try {
            // Abklingzeit 15 / 20 / 25 / 30 s, Reichweite 40 / 32 / 24 / 16 Blöcke.
            voidFx.tick(server, running, 10 + choices, 48 - choices * 8 / 5);
            tick(server);
            stalker.tick(server);
            digital.tick(server);
        } catch (Exception e) {
            e.printStackTrace();
            running = false;
            paused = true;
            say(server, "Blockspiel-Fehler (pausiert): " + e);
        }
    }

    private void tick(MinecraftServer server) {
        // Alte Schattenschwerter aus früheren Versionen entfernen.
        if (server.getTickCount() % 40 == 0) {
            Identifier sword = Identifier.parse("blockspiel:shadow_sword");
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                var inventory = player.getInventory();
                for (int i = 0; i < inventory.getContainerSize(); i++)
                    if (sword.equals(inventory.getItem(i).get(net.minecraft.core.component.DataComponents.ITEM_MODEL)))
                        inventory.setItem(i, ItemStack.EMPTY);
            }
        }
        if (!banned.isEmpty()) {
            removeBanned(server);
            removeBannedItems(server);
        }
        if (!locked.isEmpty()) keepLocks(server);
        if (!running || taskOpen) return;   // beim Popup steht das Spiel
        if (voidMode) {
            tickVoid(server);
            return;
        }
        if (runMode) {
            tickRun(server);
            return;
        }
        tickEvent(server);
        if (taskOpen) return;

        // Dimension gewechselt: sofort ein passender neuer Block, die Zeit läuft weiter.
        if (current != null && zone(server) != currentZone) current = pick(server);

        if (--ticksLeft <= 0) {
            previous = current != null ? current : lost;
            lost = null;
            if (ultra && current != null) older.add(current);
            current = pick(server);
            ticksLeft = interval;
            if (previous != null) {
                say(server, "Der letzte Block war: " + previous.name());
                history.add(previous.name());
                if (history.size() % 2 == 0) popups++;
                write(historyFile(server), history);
            }
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (ticksLeft % 20 == 0) {
                int s = ticksLeft / 20;
                String text = String.format("%02d:%02d", s / 60, s % 60);
                if (taskLeft > 0) text += " | " + task.text() + ": " + (taskLeft + 19) / 20 + "s";
                player.sendOverlayMessage(Component.literal(text));
            }
            if (player.isSpectator() || !player.isAlive()) continue;
            if (current != null && touches(player, current.blocks())) {
                lose(server, player, current);
                lost = current;
                current = null;
            }
            for (Target target : new ArrayList<>(older)) {
                if (touches(player, target.blocks())) {
                    lose(server, player, target);
                    older.remove(target);
                }
            }
        }
    }

    private Set<Block> touched(MinecraftServer server) {
        Set<Block> result = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            AABB box = player.getBoundingBox().inflate(0.05);
            for (BlockPos pos : BlockPos.betweenClosed(
                    Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                    Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ)))
                result.add(player.level().getBlockState(pos).getBlock());
        }
        return result;
    }

    private boolean touches(ServerPlayer player, Set<Block> blocks) {
        AABB box = player.getBoundingBox().inflate(0.05);
        for (BlockPos pos : BlockPos.betweenClosed(
                Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            if (blocks.contains(player.level().getBlockState(pos).getBlock())) return true;
        }
        return false;
    }

    private void lose(MinecraftServer server, ServerPlayer player, Target target) {
        banned.addAll(target.blocks());
        save(server);
        // Mit 50 % Chance kommt auch hier die Auswahl.
        if (!taskOpen && taskLeft <= 0 && random.nextBoolean()) {
            taskOpen = true;
            taskPopups++;
        }
    }

    // Entfernt verbotene Blöcke: pro Tick 4 Chunks um jeden Spieler.
    private void removeBanned(MinecraftServer server) {
        int width = RADIUS * 2 + 1;
        for (int i = 0; i < 4; i++) {
            sweep = (sweep + 1) % (width * width);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                ServerLevel level = (ServerLevel) player.level();
                int cx = (player.blockPosition().getX() >> 4) + sweep % width - RADIUS;
                int cz = (player.blockPosition().getZ() >> 4) + sweep / width - RADIUS;
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk != null) clean(level, chunk, cx, cz);
            }
        }
    }

    private void clean(ServerLevel level, LevelChunk chunk, int cx, int cz) {
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(state -> banned.contains(state.getBlock()))) continue;
            int baseY = level.getSectionYFromSectionIndex(i) << 4;
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++)
                        if (banned.contains(section.getBlockState(x, y, z).getBlock())) {
                            pos.set((cx << 4) + x, baseY + y, (cz << 4) + z);
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        }
        }
    }

    private void say(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    // Verbotene Blöcke werden im Weltordner gespeichert.
    private Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel.txt");
    }

    private void load(MinecraftServer server) {
        running = false;
        paused = false;
        banned.clear();
        started = false;
        interval = 10 * 60 * 20;
        range = 0;
        ultra = false;
        older.clear();
        taskLeft = 0;
        mobTicks = 0;
        taskOpen = false;
        eventEvery = untilEvent = 7 * 60 * 20;
        history.clear();
        runMode = false;
        runBlock = null;
        locked.clear();
        voidMode = false;
        voidActive = false;
        voidBlock = null;
        shards.clear();
        found.clear();
        zones.clear();
        colorZones = List.of();
        try {
            if (Files.exists(zoneFile(server)))
                for (String line : Files.readAllLines(zoneFile(server)))
                    zones.add(java.util.Arrays.stream(line.trim().split(" ")).mapToInt(Integer::parseInt).toArray());
        } catch (IOException | NumberFormatException e) {
            e.printStackTrace();
        }
        marks.clear();
        streak = jokers = 0;
        current = previous = lost = null;
        try {
            diceUsed = Files.exists(diceFile(server));
            if (Files.exists(voidFile(server)))
                for (String id : Files.readAllLines(voidFile(server)))
                    found.add(BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)));
            if (Files.exists(lockFile(server)))
                for (String slot : Files.readAllLines(lockFile(server))) locked.add(Integer.parseInt(slot));
            if (Files.exists(historyFile(server))) history.addAll(Files.readAllLines(historyFile(server)));
            if (Files.exists(file(server))) {
                for (String id : Files.readAllLines(file(server))) {
                    banned.add(BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)));
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private Path historyFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-verlauf.txt");
    }

    private void save(MinecraftServer server) {
        write(file(server), banned.stream()
                .map(b -> BuiltInRegistries.BLOCK.getKey(b).toString()).toList());
    }

    private void write(Path path, List<String> lines) {
        try {
            Files.write(path, lines);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
