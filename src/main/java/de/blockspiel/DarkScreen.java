package de.blockspiel;

import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

// Start von Blockvoid: ein Riss öffnet sich, der Boden bricht auf und wird ins schwarze Loch gesaugt.
public class DarkScreen extends Screen {
    private static final int IMPACT = 160;   // das Loch explodiert nach 8 Sekunden
    private static final int BLACK = 190;    // alles schwarz
    private static final int END = 260;      // 13 Sekunden
    private static SimpleSoundInstance music;
    static int musicTicks;                   // Musik läuft noch etwas weiter
    private int ticks;

    DarkScreen() {
        super(Component.literal("Blockvoid"));
    }

    private static SimpleSoundInstance sound(String id, float pitch, float volume) {
        SimpleSoundInstance s = SimpleSoundInstance.forUI(
                SoundEvent.createVariableRangeEvent(Identifier.parse(id)), pitch, volume);
        net.minecraft.client.Minecraft.getInstance().getSoundManager().play(s);
        return s;
    }

    // Wird jeden Tick vom Client aufgerufen: beendet die Musik nach 30 Sekunden.
    static void tickMusic() {
        if (musicTicks > 0 && --musicTicks == 0) {
            net.minecraft.client.Minecraft.getInstance().getSoundManager().stop(music);
        }
    }

    @Override
    public void tick() {
        ticks++;
        if (ticks == 1) {
            minecraft.getSoundManager().stop();   // Ruhe vor dem Sturm
            music = sound("music.dragon", 1.0F, 1.0F);
            musicTicks = 30 * 20;
            sound("entity.wither.spawn", 0.6F, 0.6F);
        }
        if (ticks == 30) sound("entity.ender_dragon.growl", 0.7F, 1.0F);
        if (ticks == 60) sound("block.portal.trigger", 0.6F, 0.8F);
        if (ticks == IMPACT) {
            sound("entity.generic.explode", 0.5F, 1.0F);
            sound("block.end_portal.spawn", 0.7F, 0.8F);
        }
        if (ticks == BLACK + 10) sound("entity.warden.roar", 0.7F, 1.0F);
        if (ticks >= END) onClose();
    }

    // Kein Hintergrund: die Welt bleibt sichtbar.
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        float time = ticks + a;
        int cx = width / 2;
        int horizon = height * 2 / 5;
        double max = Math.hypot(width, height);
        Random random = new Random(7);

        if (time < BLACK) {
            float shake = time < 60 ? 0 : Math.min(7.0F, (time - 60) / 14);
            graphics.pose().pushMatrix();
            graphics.pose().translate((float) Math.sin(time * 2.7) * shake, (float) Math.cos(time * 3.9) * shake);

            // Himmel mit Sternen.
            graphics.fill(-20, -20, width + 20, height + 20, 0xFF07030F);
            graphics.fill(-20, horizon - 30, width + 20, horizon, 0x403A1060);
            for (int i = 0; i < 120; i++) {
                int x = random.nextInt(Math.max(1, width));
                int y = random.nextInt(Math.max(1, height));
                if ((ticks + i) % 40 > 3) graphics.fill(x, y, x + 1, y + 1, 0xFFB0A0D0);
            }

            // Das schwarze Loch mit leuchtendem, wirbelndem Rand.
            int holeY = horizon - height / 7;
            double open = Math.min(1.0, time / 70.0);
            double radius = open * height / 9.0 * (1 + Math.max(0, time - 60) / 200.0);
            for (int i = 5; i > 0; i--)
                circle(graphics, cx, holeY, radius * (1 + i * 0.14), (26 + (5 - i) * 18) << 24 | 0x8030D0);
            for (int i = 0; i < 220; i++) {
                double far = 1.05 + ((random.nextDouble() * 1.8 - time * 0.02) % 1.8 + 1.8) % 1.8;
                double angle = random.nextDouble() * Math.PI * 2 + time * 0.09 / far;
                int x = (int) (cx + Math.cos(angle) * radius * far * 1.5);
                int y = (int) (holeY + Math.sin(angle) * radius * far * 0.55);
                graphics.fill(x, y, x + 3, y + 2, i % 3 == 0 ? 0xFFFFFFFF : 0xFFB060FF);
            }
            circle(graphics, cx, holeY, radius, 0xFF000000);

            // Der Boden aus Blöcken, von hinten nach vorne. Einer nach dem anderen reißt sich los.
            float drift = Math.min(time, 60) / 60;   // Kamerafahrt
            for (int row = 13; row >= 0; row--)
                for (int n = 0; n < 16; n++) {
                    int column = n < 8 ? -8 + n : 15 - n;   // außen zuerst
                    double leave = 60 + random.nextDouble() * 85 + (13 - row);
                    double turn = random.nextDouble() * 2 - 1;
                    int kind = random.nextInt(8);
                    double p = Math.max(0, Math.min(1, (time - leave) / 45));
                    if (p >= 1) continue;
                    double z = 3.5 + row - drift;
                    double x = column;
                    double y = 2.6;
                    double size = 1;
                    if (p > 0) {
                        double pull = p * p;
                        double targetZ = 11;
                        double targetY = (holeY - horizon) * targetZ / (height * 0.9);
                        x += (-0.5 - x) * pull + Math.sin(p * 7) * turn * 3 * (1 - p);
                        y += (targetY - y) * pull - Math.sin(p * Math.PI) * 1.5;
                        z += (targetZ - z) * pull;
                        size = 1 - 0.85 * p;
                    }
                    int color = kind == 0 ? 0x6A6A72 : kind == 1 ? 0x5A3A22 : kind == 2 ? 0x2E6A2A : 0x3C7A30;
                    cube(graphics, cx, horizon, x, y, z, size, color);
                }

            // Das Loch explodiert.
            if (time > IMPACT) {
                double part = (time - IMPACT) / (BLACK - IMPACT);
                circle(graphics, cx, holeY, part * part * max, 0xFF000000);
                ring(graphics, cx, holeY, (time - IMPACT) * 16, 0xFFFFFFFF);
                ring(graphics, cx, holeY, (time - IMPACT) * 10 - 30, 0xC0B060FF);
                if (time < IMPACT + 12)
                    graphics.fill(-20, -20, width + 20, height + 20,
                            (int) (255 * (1 - (time - IMPACT) / 12)) << 24 | 0xFFFFFF);
            }
            graphics.pose().popMatrix();
        } else {
            graphics.fill(0, 0, width, height, 0xFF000000);
            // Augen öffnen sich in der Dunkelheit.
            for (int i = 0; i < 14; i++) {
                int ex = random.nextInt(Math.max(1, width - 20)) + 10;
                int ey = random.nextInt(Math.max(1, height - 20)) + 10;
                if (time < BLACK + 8 + i * 4 || (ticks + i * 11) % 30 < 3) continue;
                graphics.fill(ex - 5, ey, ex - 2, ey + 3, 0xFFFFFFFF);
                graphics.fill(ex + 2, ey, ex + 5, ey + 3, 0xFFFFFFFF);
            }
            float grow = Math.min(1.0F, (time - BLACK) / 20);
            graphics.pose().pushMatrix();
            graphics.pose().translate(cx, height / 2.0F);
            graphics.pose().scale(7.0F - 3.0F * grow);
            graphics.centeredText(font, "BLOCKVOID", 0, -6, (int) (255 * grow) << 24 | 0xFFFFFF);
            graphics.pose().popMatrix();
            if (time > BLACK + 30) graphics.centeredText(font, "Finde das Licht...", cx, height / 2 + 30, 0xFFAAAAAA);
        }
        // Kinobalken
        int bar = (int) (Math.min(1.0F, time / 20) * height / 9);
        graphics.fill(0, 0, width, bar, 0xFF000000);
        graphics.fill(0, height - bar, width, height, 0xFF000000);
    }

    // Ein Würfel in Perspektive: Vorderseite, Oberseite und die sichtbare Seite.
    private void cube(GuiGraphicsExtractor graphics, int cx, int horizon,
                      double x, double y, double z, double size, int color) {
        double f = height * 0.9;
        double back = z + size;
        int left = (int) (cx + x * f / z), right = (int) Math.ceil(cx + (x + size) * f / z);
        int top = (int) (horizon + y * f / z), bottom = (int) Math.ceil(horizon + (y + size) * f / z);
        if (right < 0 || left > width || top > height || bottom < 0) return;
        double fog = Math.max(0.2, Math.min(1, 1.25 - z / 18));
        if (y > 0) {   // Oberseite
            int far = (int) (horizon + y * f / back);
            int step = Math.max(1, (top - far) / 10);
            for (int row = far; row < top; row += step) {
                double depth = y * f / Math.max(1, row - horizon);
                graphics.fill((int) (cx + x * f / depth), row, (int) Math.ceil(cx + (x + size) * f / depth),
                        Math.min(top, row + step), shade(color, fog * 1.3));
            }
        }
        double side = x > 0 ? x : x + size < 0 ? x + size : 0;
        if (side != 0) {
            int near = (int) (cx + side * f / z);
            int far = (int) (cx + side * f / back);
            int step = Math.max(1, Math.abs(near - far) / 10);
            for (int column = Math.min(near, far); column < Math.max(near, far); column += step) {
                double depth = side * f / (column == cx ? 1 : column - cx);
                graphics.fill(column, (int) (horizon + y * f / depth),
                        Math.min(Math.max(near, far), column + step),
                        (int) Math.ceil(horizon + (y + size) * f / depth), shade(color, fog * 0.65));
            }
        }
        graphics.fill(left, top, right, bottom, shade(color, fog * 0.35));
        graphics.fill(left + 1, top + 1, right - 1, bottom - 1, shade(color, fog * 0.95));
    }

    private static int shade(int color, double light) {
        int r = (int) Math.min(255, (color >> 16 & 255) * light);
        int g = (int) Math.min(255, (color >> 8 & 255) * light);
        int b = (int) Math.min(255, (color & 255) * light);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    // Kreis aus waagerechten Streifen.
    private void circle(GuiGraphicsExtractor graphics, int cx, int cy, double radius, int color) {
        for (int y = -20; y < height + 20; y += 2) {
            double dy = y + 1 - cy;
            if (Math.abs(dy) >= radius) continue;
            int half = (int) Math.ceil(Math.sqrt(radius * radius - dy * dy));
            graphics.fill(cx - half, y, cx + half, y + 2, color);
        }
    }

    private void ring(GuiGraphicsExtractor graphics, int cx, int cy, double radius, int color) {
        if (radius <= 0 || radius > width + height) return;
        for (int i = 0; i < 240; i++) {
            int x = (int) (cx + Math.cos(i * Math.PI / 120) * radius);
            int y = (int) (cy + Math.sin(i * Math.PI / 120) * radius);
            graphics.fill(x - 4, y - 4, x + 4, y + 4, color);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
