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
import net.minecraft.world.damagesource.DamageSource;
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
    private static final int CUTSCENE = 9 * 20;

    private enum Phase { OFF, WAITING, CUTSCENE, HUNT }

    static volatile boolean cutscene;       // der Client blendet dann die Leiste aus
    private Phase phase = Phase.OFF;
    private boolean paused;
    private int difficulty;                  // 0 = einfach, 1 = mittel, 2 = schwer
    private BlockPos spawn;
    private String dimension = "";

    // Ein Verfolger. Er wird hier geführt, der Zombie ist nur die sichtbare Figur.
    private static final class Body {
        final boolean helper;           // Verstärkung: größer und langsamer
        Mob mob;
        BlockPos at, from;
        int stepTime;
        int stepLength = 1;
        int wait;

        Body(boolean helper, BlockPos pos) {
            this.helper = helper;
            at = from = pos;
        }

        int height() {
            return helper ? 3 : 2;
        }
    }

    private static final int MAX_HELPERS = 3;
    private final List<Body> bodies = new ArrayList<>();   // Platz 0 ist der Jäger
    private ServerLevel level;
    private boolean hit;             // der Jäger wurde geschlagen
    private int helperCooldown;
    private int stun;
    private boolean dragonBefore;    // Drache war schon beim Start besiegt

    private int scene;
    private double backX, backY, backZ;
    private float backYaw, backPitch;
    private boolean creative;

    private int countdown;
    private int cooldown;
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
        dragonBefore = dragonDead(server, player);
        Blockspiel.started = true;
        say(server, "BLOCKHUNT gestartet. Noch ist alles ruhig ...");
    }

    void togglePause(MinecraftServer server) {
        if (phase == Phase.CUTSCENE) return;
        paused = !paused;
        say(server, paused ? "Game paused" : "Game started");
    }

    void tick(MinecraftServer server) {
        cutscene = phase == Phase.CUTSCENE && !paused;
        if (phase == Phase.OFF || paused) return;
        ServerPlayer player = host(server);
        if (player == null) return;
        // Gewonnen hat man nur, wenn man das Spiel durchspielt (Enderdrache).
        if (!dragonBefore && server.getTickCount() % 20 == 0 && dragonDead(server, player)) {
            if (phase == Phase.CUTSCENE) endScene(server, player);
            title(server, player.getStringUUID(), "DURCHGESPIELT!", "gold");
            say(server, "Der Enderdrache ist tot. Du hast gewonnen!");
            clear();
            Blockspiel.started = false;
            return;
        }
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
        bodies.clear();
        bodies.add(new Body(false, spawn));
        scene = 0;
        phase = Phase.CUTSCENE;
        run(server, "gamemode spectator " + player.getStringUUID());
    }

    private void tickScene(MinecraftServer server, ServerPlayer player) {
        scene++;
        String id = player.getStringUUID();
        // Kamera fährt langsam auf den Spawn zu.
        double back = 9 - 4.0 * scene / CUTSCENE;
        run(server, "execute at " + id + " run tp " + id + " " + (spawn.getX() + 0.5) + " " + (spawn.getY() + 3) + " "
                + (spawn.getZ() + 0.5 + back) + " facing " + (spawn.getX() + 0.5) + " " + (spawn.getY() + 1)
                + " " + (spawn.getZ() + 0.5));
        if (scene == 40) {
            appear(server, bodies.get(0));
            run(server, "execute at " + id + " run playsound minecraft:entity.lightning_bolt.thunder master "
                    + id + " ~ ~ ~ 1 0.6");
            title(server, id, "Er ist erwacht", "dark_red");
        }
        if (scene == 100) title(server, id, "Lauf.", "red");
        if (scene > 100) move(server, bodies.get(0), spawn.south(20));   // er läuft auf die Kamera zu
        if (scene >= CUTSCENE) {
            endScene(server, player);
            phase = Phase.HUNT;
            countdown = cooldown = helperCooldown = 0;
        }
    }

    private void endScene(MinecraftServer server, ServerPlayer player) {
        run(server, "execute at " + player.getStringUUID() + " run tp " + player.getStringUUID() + " " + backX + " " + backY + " " + backZ
                + " " + backYaw + " " + backPitch);
        run(server, "gamemode " + (creative ? "creative " : "survival ") + player.getStringUUID());
    }

    private void tickHunt(MinecraftServer server, ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;

        // Andere Dimension (Nether, End): alle folgen nach 15 Sekunden.
        if (player.level() != level) {
            if (++follow < 15 * 20) return;
            level = (ServerLevel) player.level();
            int gap = 30;
            for (Body body : bodies) {
                removeMob(body);
                body.at = body.from = player.blockPosition().offset(gap, 0, 0);
                gap += 6;
            }
            say(server, "Er ist dir gefolgt ...");
        }
        follow = 0;

        if (stun > 0) stun--;
        else for (Body body : bodies) move(server, body, player.blockPosition());

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (stun > 0 || p.level() != level || p.isSpectator() || p.isCreative() || !p.isAlive()) continue;
            if (bodies.stream().noneMatch(b -> b.mob != null
                    && b.mob.getBoundingBox().inflate(0.2).intersects(p.getBoundingBox()))) continue;
            run(server, "kill " + p.getStringUUID());
            say(server, "Er hat dich erwischt. GAME OVER");
            clear();
            Blockspiel.started = false;
            return;
        }

        if (helperCooldown > 0) helperCooldown--;
        if (hit) {
            hit = false;
            summon(server, player);
        }

        if (cooldown > 0) {
            cooldown--;
            return;
        }
        boolean near = player.blockPosition().distSqr(bodies.get(0).at) <= NEAR * NEAR;
        if (!near) {
            if (countdown > 0) player.sendOverlayMessage(Component.literal("Countdown abgebrochen"));
            countdown = 0;
            return;
        }
        if (countdown == 0) countdown = 30 * 20;
        if (--countdown == 0) {
            stun = 10 * 20;
            cooldown = 60 * 20;
            say(server, "Du hast durchgehalten! Alle Verfolger sind 10 Sekunden betäubt.");
        } else if (countdown % 20 == 19 || countdown % 20 == 0) {
            player.sendOverlayMessage(Component.literal("Bleib in seiner Nähe: " + (countdown + 19) / 20 + " s"));
        }
    }

    // Schlägt man den Jäger, ruft er Verstärkung.
    private void summon(MinecraftServer server, ServerPlayer player) {
        if (helperCooldown > 0 || bodies.size() > MAX_HELPERS) return;
        helperCooldown = 20 * 20;
        // Weit genug weg vom Spieler, damit er nicht sofort tot ist.
        Body body = new Body(true, player.blockPosition().offset(bodies.size() % 2 == 0 ? 20 : -20, 0, 0));
        bodies.add(body);
        String id = player.getStringUUID();
        run(server, "execute at " + id + " run playsound minecraft:entity.zombie_villager.cure master "
                + id + " ~ ~ ~ 1 0.5");
        title(server, id, "Verstärkung!", "dark_red");
    }

    private boolean dragonDead(MinecraftServer server, ServerPlayer player) {
        var advancement = server.getAdvancements().get(Identifier.parse("end/kill_dragon"));
        return advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    // Portale (samt Rahmen) und unzerstörbare Blöcke bleiben.
    private static boolean keep(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getDestroySpeed(level, pos) < 0) return true;
        String n = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return n.equals("nether_portal") || n.startsWith("end_portal") || n.equals("end_gateway")
                || n.equals("obsidian");
    }

    private void appear(MinecraftServer server, Body body) {
        removeMob(body);
        var entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("zombie"))
                .create(level, EntitySpawnReason.TRIGGERED);
        if (!(entity instanceof Mob m)) return;
        m.setPos(body.at.getX() + 0.5, body.at.getY(), body.at.getZ() + 0.5);
        m.setNoAi(true);             // wir bewegen ihn selbst
        m.setPersistenceRequired();
        m.setGlowingTag(true);
        level.addFreshEntity(m);
        body.mob = m;
        String id = m.getStringUUID();
        run(server, "data merge entity " + id + " {IsBaby:0b}");   // nie als Baby
        // Eigene Haut: vier Rüstungsteile mit eigener Textur bedecken ihn komplett.
        String[][] parts = {{"head", "helmet"}, {"chest", "chestplate"}, {"legs", "leggings"}, {"feet", "boots"}};
        for (String[] part : parts)
            run(server, "item replace entity " + id + " armor." + part[0] + " with minecraft:netherite_" + part[1]
                    + "[equippable={slot:\"" + part[0] + "\",asset_id:\"blockspiel:hunter\"}]");
        if (body.helper) run(server, "attribute " + id + " minecraft:scale base set 1.5");
        run(server, "team add bh_hunter");
        run(server, "team modify bh_hunter color dark_red");
        run(server, "team join bh_hunter " + id);
    }

    // Ein Schritt dauert je nach Schwierigkeit 14 / 10 / 7 Ticks, Graben kostet extra.
    private void move(MinecraftServer server, Body body, BlockPos goal) {
        BlockPos at = body.at;
        boolean loaded = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null;
        if (loaded && (body.mob == null || !body.mob.isAlive())) appear(server, body);
        Mob mob = body.mob;

        if (body.stepTime < body.stepLength) body.stepTime++;
        if (mob != null) {
            double t = (double) body.stepTime / body.stepLength;
            mob.setPos(body.from.getX() + 0.5 + (at.getX() - body.from.getX()) * t,
                    body.from.getY() + (at.getY() - body.from.getY()) * t,
                    body.from.getZ() + 0.5 + (at.getZ() - body.from.getZ()) * t);
        }
        if (body.stepTime < body.stepLength) return;
        if (body.wait > 0) {
            body.wait--;
            return;
        }

        int speed = new int[] {14, 10, 7}[difficulty];
        boolean tower = false;
        BlockPos next;
        if (loaded) {
            Step step = path(at, goal, body.height());
            if (step == null) return;
            if (!step.dig.isEmpty()) {
                // Erst die Blöcke zerstören, im nächsten Schritt weitergehen.
                for (BlockPos p : step.dig) level.destroyBlock(p, false);
                body.wait = new int[] {30, 20, 12}[difficulty];
                return;
            }
            if (step.build) level.setBlock(step.pos.below(), Blocks.COBBLESTONE.defaultBlockState(), 3);
            next = step.pos;
            tower = step.build && next.getY() > at.getY();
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
        body.from = at;
        body.at = next;
        body.stepTime = 0;
        // Hochbauen dauert viel länger, die Verstärkung ist immer um die Hälfte langsamer.
        int ticks = tower ? new int[] {60, 45, 35}[difficulty] : speed;
        body.stepLength = body.helper ? ticks * 3 / 2 : ticks;
    }

    private record Step(BlockPos pos, List<BlockPos> dig, boolean build) {}

    private record Node(BlockPos pos, int cost, int score, Step first) {}

    private static final int[][] MOVES = {
            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1},
            {1, 1, 0}, {-1, 1, 0}, {0, 1, 1}, {0, 1, -1},
            {1, -1, 0}, {-1, -1, 0}, {0, -1, 1}, {0, -1, -1},
            {0, 1, 0}, {0, -1, 0}};

    // A*-Suche: laufen, klettern, graben, hochbauen, Brücken. Liefert nur den ersten Schritt.
    private Step path(BlockPos start, BlockPos goal, int height) {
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
                List<BlockPos> cells = new ArrayList<>();
                for (int h = 0; h < height; h++) cells.add(q.above(h));
                boolean sideways = m[0] != 0 || m[2] != 0;
                if (sideways && m[1] == 1) cells.add(node.pos.above(height));
                if (sideways && m[1] == -1) cells.add(q.above(height));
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

    // false = kein Schaden. Die Verfolger sind unverwundbar, ein Schlag auf den Jäger wird gemerkt.
    boolean allowDamage(LivingEntity target, DamageSource source) {
        for (int i = 0; i < bodies.size(); i++) {
            if (bodies.get(i).mob != target) continue;
            if (i == 0 && phase == Phase.HUNT && source.getDirectEntity() instanceof ServerPlayer) hit = true;
            return false;
        }
        return true;
    }

    private void removeMob(Body body) {
        if (body.mob != null) body.mob.discard();
        body.mob = null;
    }

    private void clear() {
        bodies.forEach(this::removeMob);
        bodies.clear();
        phase = Phase.OFF;
        cutscene = false;
        hit = false;
        countdown = cooldown = helperCooldown = stun = follow = 0;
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
                BlockPos p = phase == Phase.HUNT && level == server.overworld() ? bodies.get(0).at : spawn;
                Files.writeString(file(server), phase + " " + difficulty + " " + dimension + " "
                        + spawn.getX() + " " + spawn.getY() + " " + spawn.getZ() + " "
                        + p.getX() + " " + p.getY() + " " + p.getZ() + " " + Math.max(0, bodies.size() - 1) + " " + dragonBefore);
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
            BlockPos p = new BlockPos(Integer.parseInt(s[6]), Integer.parseInt(s[7]), Integer.parseInt(s[8]));
            bodies.add(new Body(false, p));
            level = server.overworld();
            int helpers = s.length > 9 ? Integer.parseInt(s[9]) : 0;
            for (int i = 0; i < helpers; i++) bodies.add(new Body(true, p.offset(6 * (i + 1), 0, 0)));
            dragonBefore = s.length > 10 && Boolean.parseBoolean(s[10]);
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
