package de.blockspiel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

// BLOCKHUNT: ein Zombie, der immer kommt. Er gräbt, baut und hört nie auf.
final class Stalker {
    private static final int START_DISTANCE = 100;   // Blöcke vom Start, dann die Cutscene
    private static final int NEAR = 12;              // "in der Nähe"
    private static final int RADIUS = 10;            // Explosion
    private static final int CUTSCENE = 9 * 20;

    private enum Phase { OFF, WAITING, CUTSCENE, HUNT }

    private Phase phase = Phase.OFF;
    private boolean paused;
    private int difficulty;                  // 0 = einfach, 1 = mittel, 2 = schwer
    private BlockPos spawn;
    private String dimension = "";

    // Der Jäger wird hier geführt, der Zombie ist nur die sichtbare Figur.
    private Mob mob;
    private BlockPos at;
    private BlockPos from;
    private ServerLevel level;
    private int stepTime;
    private int stepLength = 1;
    private int wait;

    private int scene;
    private double backX, backY, backZ;
    private float backYaw, backPitch;
    private boolean creative;

    private int countdown;
    private int cooldown;
    private int protect;
    private int follow;

    boolean active() {
        return phase != Phase.OFF;
    }

    void start(MinecraftServer server, int level) {
        ServerPlayer player = host(server);
        if (player == null) return;
        clear();
        difficulty = level;
        spawn = player.blockPosition();
        dimension = dim(player);
        phase = Phase.WAITING;
        paused = false;
        Blockspiel.started = true;
        say(server, "BLOCKHUNT gestartet. Noch ist alles ruhig ...");
    }

    void togglePause(MinecraftServer server) {
        if (phase == Phase.CUTSCENE) return;
        paused = !paused;
        say(server, paused ? "Game paused" : "Game started");
    }

    void tick(MinecraftServer server) {
        if (protect > 0) protect--;
        if (phase == Phase.OFF || paused) return;
        ServerPlayer player = host(server);
        if (player == null) return;
        if (phase == Phase.WAITING) {
            double dx = player.getX() - spawn.getX();
            double dz = player.getZ() - spawn.getZ();
            if (player.isAlive() && dim(player).equals(dimension)
                    && dx * dx + dz * dz >= START_DISTANCE * START_DISTANCE) startScene(server, player);
        } else if (phase == Phase.CUTSCENE) {
            tickScene(server, player);
        } else {
            tickHunt(server, player);
        }
    }

    private void startScene(MinecraftServer server, ServerPlayer player) {
        backX = player.getX();
        backY = player.getY();
        backZ = player.getZ();
        backYaw = player.getYRot();
        backPitch = player.getXRot();
        creative = player.isCreative();
        level = (ServerLevel) player.level();
        at = from = spawn;
        scene = 0;
        phase = Phase.CUTSCENE;
        run(server, "gamemode spectator " + player.getStringUUID());
    }

    private void tickScene(MinecraftServer server, ServerPlayer player) {
        scene++;
        String id = player.getStringUUID();
        // Kamera fährt langsam auf den Spawn zu.
        double back = 9 - 4.0 * scene / CUTSCENE;
        run(server, "tp " + id + " " + (spawn.getX() + 0.5) + " " + (spawn.getY() + 3) + " "
                + (spawn.getZ() + 0.5 + back) + " facing " + (spawn.getX() + 0.5) + " " + (spawn.getY() + 1)
                + " " + (spawn.getZ() + 0.5));
        if (scene == 40) {
            appear(server);
            run(server, "execute at " + id + " run playsound minecraft:entity.lightning_bolt.thunder master "
                    + id + " ~ ~ ~ 1 0.6");
            title(server, id, "Er ist erwacht", "dark_red");
        }
        if (scene == 100) title(server, id, "Lauf.", "red");
        if (scene > 100) move(server, spawn.south(20));   // er läuft auf die Kamera zu
        if (scene >= CUTSCENE) {
            endScene(server, player);
            phase = Phase.HUNT;
            countdown = cooldown = 0;
        }
    }

    private void endScene(MinecraftServer server, ServerPlayer player) {
        run(server, "tp " + player.getStringUUID() + " " + backX + " " + backY + " " + backZ
                + " " + backYaw + " " + backPitch);
        run(server, "gamemode " + (creative ? "creative " : "survival ") + player.getStringUUID());
    }

    private void tickHunt(MinecraftServer server, ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;

        // Andere Dimension: er folgt nach 15 Sekunden durch.
        if (player.level() != level) {
            if (++follow < 15 * 20) return;
            removeMob();
            level = (ServerLevel) player.level();
            at = from = player.blockPosition().offset(30, 0, 0);
            say(server, "Er ist dir gefolgt ...");
        }
        follow = 0;

        if (wait > 100) wait--;        // nach der Explosion betäubt
        else move(server, player.blockPosition());
        if (wait > 100) return;

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != level || p.isSpectator() || p.isCreative() || !p.isAlive()) continue;
            if (mob == null || !mob.getBoundingBox().inflate(0.2).intersects(p.getBoundingBox())) continue;
            run(server, "kill " + p.getStringUUID());
            say(server, "Er hat dich erwischt. GAME OVER");
            clear();
            Blockspiel.started = false;
            return;
        }

        if (cooldown > 0) {
            cooldown--;
            return;
        }
        boolean near = player.blockPosition().distSqr(at) <= NEAR * NEAR;
        if (!near) {
            if (countdown > 0) player.sendOverlayMessage(Component.literal("Countdown abgebrochen"));
            countdown = 0;
            return;
        }
        if (countdown == 0) countdown = 30 * 20;
        if (--countdown == 0) {
            explode(server, player);
        } else if (countdown % 20 == 19 || countdown % 20 == 0) {
            player.sendOverlayMessage(Component.literal("Bleib in seiner Nähe: " + (countdown + 19) / 20 + " s"));
        }
    }

    // Kein echter Explosionsschaden: die Blöcke werden einfach entfernt.
    private void explode(MinecraftServer server, ServerPlayer player) {
        BlockPos c = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-RADIUS, -RADIUS, -RADIUS),
                c.offset(RADIUS, RADIUS, RADIUS))) {
            if (p.distSqr(c) > RADIUS * RADIUS) continue;
            BlockState state = level.getBlockState(p);
            if (!state.isAir() && !keep(level, p, state))
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        String id = player.getStringUUID();
        run(server, "execute at " + id + " run particle minecraft:explosion_emitter ~ ~1 ~ 4 2 4 0 12");
        run(server, "execute at " + id + " run playsound minecraft:entity.generic.explode master " + id + " ~ ~ ~ 2 0.7");
        protect = 8 * 20;            // auch der Sturz danach tut nichts
        wait = 100 + 10 * 20;        // Zombie 10 s betäubt
        cooldown = 60 * 20;
        say(server, "BOOM! Der Jäger ist 10 Sekunden betäubt.");
    }

    // Portale (samt Rahmen) und unzerstörbare Blöcke bleiben.
    private static boolean keep(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getDestroySpeed(level, pos) < 0) return true;
        String n = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return n.equals("nether_portal") || n.startsWith("end_portal") || n.equals("end_gateway")
                || n.equals("obsidian");
    }

    private void appear(MinecraftServer server) {
        removeMob();
        var entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("zombie"))
                .create(level, EntitySpawnReason.TRIGGERED);
        if (!(entity instanceof Mob m)) return;
        m.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        m.setNoAi(true);             // wir bewegen ihn selbst
        m.setPersistenceRequired();
        m.setGlowingTag(true);
        level.addFreshEntity(m);
        mob = m;
        String id = m.getStringUUID();
        run(server, "item replace entity " + id + " armor.head with minecraft:netherite_helmet");
        run(server, "item replace entity " + id + " armor.chest with minecraft:netherite_chestplate");
        run(server, "data merge entity " + id + " {Invulnerable:1b}");
        run(server, "team add bh_hunter");
        run(server, "team modify bh_hunter color dark_red");
        run(server, "team join bh_hunter " + id);
    }

    // Ein Schritt dauert je nach Schwierigkeit 14 / 10 / 7 Ticks, Graben kostet extra.
    private void move(MinecraftServer server, BlockPos goal) {
        boolean loaded = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null;
        if (loaded && (mob == null || !mob.isAlive())) appear(server);

        if (stepTime < stepLength) stepTime++;
        if (mob != null) {
            double t = (double) stepTime / stepLength;
            mob.setPos(from.getX() + 0.5 + (at.getX() - from.getX()) * t,
                    from.getY() + (at.getY() - from.getY()) * t,
                    from.getZ() + 0.5 + (at.getZ() - from.getZ()) * t);
        }
        if (stepTime < stepLength) return;
        if (wait > 0) {
            wait--;
            return;
        }

        int speed = new int[] {14, 10, 7}[difficulty];
        BlockPos next;
        if (loaded) {
            Step step = path(at, goal);
            if (step == null) return;
            if (!step.dig.isEmpty()) {
                // Erst die Blöcke zerstören, im nächsten Schritt weitergehen.
                for (BlockPos p : step.dig) level.destroyBlock(p, false);
                wait = new int[] {30, 20, 12}[difficulty];
                return;
            }
            if (step.build) level.setBlock(step.pos.below(), Blocks.COBBLESTONE.defaultBlockState(), 3);
            next = step.pos;
        } else {
            // Ungeladene Gegend: er läuft unsichtbar weiter auf dich zu.
            next = at.offset(Integer.signum(goal.getX() - at.getX()),
                    Integer.signum(goal.getY() - at.getY()), Integer.signum(goal.getZ() - at.getZ()));
        }
        if (next.equals(at)) return;
        if (mob != null) {
            float yaw = (float) Math.toDegrees(Math.atan2(-(next.getX() - at.getX()), next.getZ() - at.getZ()));
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
        }
        from = at;
        at = next;
        stepTime = 0;
        stepLength = speed;
    }

    private record Step(BlockPos pos, List<BlockPos> dig, boolean build) {}

    private record Node(BlockPos pos, int cost, int score, Step first) {}

    private static final int[][] MOVES = {
            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1},
            {1, 1, 0}, {-1, 1, 0}, {0, 1, 1}, {0, 1, -1},
            {1, -1, 0}, {-1, -1, 0}, {0, -1, 1}, {0, -1, -1},
            {0, 1, 0}, {0, -1, 0}};

    // A*-Suche: laufen, klettern, graben, hochbauen, Brücken. Liefert nur den ersten Schritt.
    private Step path(BlockPos start, BlockPos goal) {
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Integer.compare(a.score, b.score));
        Map<BlockPos, Integer> best = new HashMap<>();
        open.add(new Node(start, 0, start.distManhattan(goal), null));
        best.put(start, 0);
        Node closest = null;
        int closestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < 3000 && !open.isEmpty(); i++) {
            Node node = open.poll();
            int distance = node.pos.distManhattan(goal);
            if (node.first != null && distance < closestDistance) {
                closest = node;
                closestDistance = distance;
            }
            if (distance == 0) break;
            for (int[] m : MOVES) {
                BlockPos q = node.pos.offset(m[0], m[1], m[2]);
                if (level.getChunkSource().getChunkNow(q.getX() >> 4, q.getZ() >> 4) == null) continue;
                List<BlockPos> cells = new ArrayList<>(List.of(q, q.above()));
                boolean sideways = m[0] != 0 || m[2] != 0;
                if (sideways && m[1] == 1) cells.add(node.pos.above(2));
                if (sideways && m[1] == -1) cells.add(q.above(2));
                List<BlockPos> dig = new ArrayList<>();
                boolean blocked = false;
                for (BlockPos p : cells) {
                    BlockState state = level.getBlockState(p);
                    if (state.getCollisionShape(level, p).isEmpty()) continue;
                    if (keep(level, p, state)) blocked = true;
                    dig.add(p);
                }
                if (blocked) continue;
                // Ohne Boden muss er bauen (außer er will nach unten).
                boolean build = m[1] >= 0 && level.getBlockState(q.below()).getCollisionShape(level, q.below()).isEmpty();
                int cost = node.cost + 1 + dig.size() * 3 + (build ? 2 : 0);
                if (cost >= best.getOrDefault(q, Integer.MAX_VALUE)) continue;
                best.put(q, cost);
                Step first = node.first != null ? node.first : new Step(q, dig, build);
                open.add(new Node(q, cost, cost + q.distManhattan(goal), first));
            }
        }
        return closest == null ? null : closest.first;
    }

    // false = kein Schaden.
    boolean allowDamage(LivingEntity target, DamageSource source) {
        if (mob != null && target == mob) return false;
        if (protect == 0 || !(target instanceof ServerPlayer)) return true;
        if (source.is(DamageTypes.GENERIC_KILL)) return true;
        return !(source.is(DamageTypeTags.IS_FALL) || source.getEntity() == null);
    }

    private void removeMob() {
        if (mob != null) mob.discard();
        mob = null;
    }

    private void clear() {
        removeMob();
        phase = Phase.OFF;
        stepTime = 0;
        stepLength = 1;
        wait = countdown = cooldown = protect = follow = 0;
    }

    private Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("blockspiel-hunt.txt");
    }

    // Beim Verlassen speichern, beim Laden geht die Jagd weiter.
    void save(MinecraftServer server) {
        try {
            ServerPlayer player = host(server);
            if (phase == Phase.CUTSCENE && player != null) {
                endScene(server, player);
                phase = Phase.HUNT;
            }
            if (phase == Phase.OFF) Files.deleteIfExists(file(server));
            else {
                // Der Jäger wird beim Laden wieder am Start abgesetzt, wenn er in einer anderen Dimension war.
                BlockPos p = phase == Phase.HUNT && level == server.overworld() ? at : spawn;
                Files.writeString(file(server), phase + " " + difficulty + " " + dimension + " "
                        + spawn.getX() + " " + spawn.getY() + " " + spawn.getZ() + " "
                        + p.getX() + " " + p.getY() + " " + p.getZ());
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        clear();
    }

    void load(MinecraftServer server) {
        clear();
        try {
            if (!Files.exists(file(server))) return;
            String[] s = Files.readString(file(server)).trim().split(" ");
            phase = Phase.valueOf(s[0]);
            difficulty = Integer.parseInt(s[1]);
            dimension = s[2];
            spawn = new BlockPos(Integer.parseInt(s[3]), Integer.parseInt(s[4]), Integer.parseInt(s[5]));
            at = from = new BlockPos(Integer.parseInt(s[6]), Integer.parseInt(s[7]), Integer.parseInt(s[8]));
            level = server.overworld();
            paused = false;
            Blockspiel.started = true;
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
    }

    private static String dim(ServerPlayer player) {
        return String.valueOf(player.level().dimension()).replace(" ", "");
    }

    private static ServerPlayer host(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        return players.isEmpty() ? null : players.get(0);
    }

    private static void title(MinecraftServer server, String id, String text, String color) {
        run(server, "title " + id + " title {\"text\":\"" + text + "\",\"color\":\"" + color + "\",\"bold\":true}");
    }

    private static void say(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }
}
