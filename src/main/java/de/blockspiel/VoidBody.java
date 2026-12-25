package de.blockspiel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// Der sichtbare Körper des Voidfressers aus Block-Anzeigen. Der Zombie darin ist unsichtbar.
final class VoidBody {
    private record Part(Entity entity, int group) {}   // Gruppe 0 = Rumpf, 1 und 2 = Beine

    private final Mob mob;
    private final MinecraftServer server;
    private final List<Part> parts = new ArrayList<>();
    private double walked;
    private double lastX, lastZ;
    private int age;

    VoidBody(MinecraftServer server, Mob mob) {
        this.server = server;
        this.mob = mob;
        lastX = mob.getX();
        lastZ = mob.getZ();

        // Rumpf: hinten ein dicker Hinterleib, vorne die Brust, oben Stacheln.
        box("black_concrete", 0, 2.0F, -0.8F, 1.5F, 1.1F, 1.7F, false);
        box("crying_obsidian", 0, 2.1F, -1.7F, 1.1F, 0.9F, 0.7F, false);
        box("black_concrete", 0, 2.2F, 0.5F, 0.9F, 0.8F, 1.0F, false);
        for (int i = 0; i < 4; i++) {
            float z = -1.6F + i * 0.55F;
            limb("blackstone", 0, 0, 2.5F, z, 0, 3.4F + (i % 2) * 0.35F, z - 0.45F, 0.16F);
        }
        // Kopf mit weit offenem Maul.
        box("black_concrete", 0, 2.55F, 1.45F, 1.3F, 0.7F, 0.9F, false);
        box("black_concrete", 0, 1.55F, 1.45F, 1.1F, 0.3F, 0.9F, false);
        box("redstone_block", 0, 1.95F, 1.25F, 0.8F, 0.5F, 0.4F, false);
        for (int i = 0; i < 5; i++) {
            float x = -0.48F + i * 0.24F;
            limb("quartz_block", 0, x, 2.22F, 1.85F, x, i % 2 == 0 ? 1.82F : 1.98F, 1.9F, 0.11F);
            limb("quartz_block", 0, x, 1.68F, 1.85F, x, i % 2 == 0 ? 1.98F : 2.14F, 1.9F, 0.09F);
        }
        // Viele ungleiche Augen, sie leuchten auch im Dunkeln.
        float[][] eyes = {{-0.4F, 2.75F, 0.2F}, {0.38F, 2.7F, 0.26F}, {-0.12F, 2.95F, 0.11F},
                {0.14F, 3.0F, 0.08F}, {-0.55F, 2.52F, 0.09F}, {0.57F, 2.95F, 0.1F}};
        for (float[] e : eyes) box("sea_lantern", 0, e[1], 1.9F, e[2], e[2] * 0.6F, 0.05F, true, e[0]);
        // Greifzangen.
        for (int side = -1; side <= 1; side += 2) {
            limb("blackstone", 0, side * 0.6F, 1.9F, 1.6F, side * 0.95F, 1.6F, 2.3F, 0.16F);
            limb("quartz_block", 0, side * 0.95F, 1.6F, 2.3F, side * 0.45F, 1.45F, 2.7F, 0.1F);
        }
        // Sechs lange, geknickte Beine. Die Knie stehen über dem Rücken.
        float[] zs = {0.8F, 0.0F, -0.8F};
        for (int i = 0; i < 3; i++)
            for (int side = -1; side <= 1; side += 2) {
                int group = (i + (side > 0 ? 1 : 0)) % 2 + 1;
                float z = zs[i];
                float out = z * 2.0F;
                limb("black_concrete", group, side * 0.6F, 2.0F, z, side * 1.7F, 3.5F, z + out * 0.4F, 0.26F);
                limb("black_concrete", group, side * 1.7F, 3.5F, z + out * 0.4F, side * 2.4F, 1.4F, z + out * 0.8F, 0.2F);
                limb("blackstone", group, side * 2.4F, 1.4F, z + out * 0.8F, side * 2.7F, 0.0F, z + out, 0.12F);
            }
        update();
    }

    // Quader, mittig um x = cx.
    private void box(String block, int group, float y, float z, float w, float h, float d, boolean bright) {
        box(block, group, y, z, w, h, d, bright, 0);
    }

    private void box(String block, int group, float y, float z, float w, float h, float d, boolean bright, float cx) {
        add(block, group, new Vector3f(cx - w / 2, y - h / 2, z - d / 2), new Vector3f(w, h, d),
                new Quaternionf(), bright);
    }

    // Balken von Punkt A nach Punkt B.
    private void limb(String block, int group, float ax, float ay, float az, float bx, float by, float bz, float thick) {
        Vector3f direction = new Vector3f(bx - ax, by - ay, bz - az);
        float length = direction.length();
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), direction.normalize());
        Vector3f corner = turn.transform(new Vector3f(thick / 2, 0, thick / 2));
        add(block, group, new Vector3f(ax, ay, az).sub(corner), new Vector3f(thick, length, thick), turn,
                block.equals("quartz_block"));
    }

    private void add(String block, int group, Vector3f move, Vector3f scale, Quaternionf turn, boolean bright) {
        Entity entity = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("block_display"))
                .create((ServerLevel) mob.level(), EntitySpawnReason.TRIGGERED);
        if (entity == null) return;
        entity.setPos(mob.getX(), mob.getY(), mob.getZ());
        mob.level().addFreshEntity(entity);
        String data = String.format(Locale.ROOT,
                "{block_state:{Name:\"minecraft:%s\"},teleport_duration:2,transformation:{"
                        + "translation:[%.3ff,%.3ff,%.3ff],scale:[%.3ff,%.3ff,%.3ff],"
                        + "left_rotation:[%.4ff,%.4ff,%.4ff,%.4ff],right_rotation:[0f,0f,0f,1f]}%s}",
                block, move.x, move.y, move.z, scale.x, scale.y, scale.z, turn.x, turn.y, turn.z, turn.w,
                bright ? ",brightness:{sky:15,block:15}" : ",Glowing:1b,glow_color_override:5963912");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "data merge entity " + entity.getStringUUID() + " " + data);
        parts.add(new Part(entity, group));
    }

    // Folgt dem Zombie. Beim Laufen heben sich abwechselnd je drei Beine.
    void update() {
        double step = Math.hypot(mob.getX() - lastX, mob.getZ() - lastZ);
        walked += step;
        lastX = mob.getX();
        lastZ = mob.getZ();
        double swing = Math.sin(walked * 5);
        for (Part part : parts) {
            double lift = part.group == 0 ? Math.sin(age / 7.0) * 0.08
                    : Math.max(0, part.group == 1 ? swing : -swing) * 0.35;
            part.entity.setPos(mob.getX(), mob.getY() + lift, mob.getZ());
            part.entity.setYRot(mob.getYRot());
        }
        if (++age % 50 == 0)
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    "execute at " + mob.getStringUUID()
                            + " run playsound minecraft:entity.warden.heartbeat hostile @a ~ ~ ~ 2 0.6");
    }

    boolean alive() {
        return mob.isAlive();
    }

    void remove() {
        parts.forEach(p -> p.entity.discard());
        parts.clear();
    }
}
