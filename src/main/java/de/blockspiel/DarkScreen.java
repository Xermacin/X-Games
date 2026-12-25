package de.blockspiel;

import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

// Start von Blockvoid: ein Meteor schlägt ein und die Welt versinkt in Dunkelheit.
public class DarkScreen extends Screen {
    private static final int IMPACT = 60;    // Einschlag nach 3 Sekunden
    private static final int BLACK = 110;    // alles schwarz
    private static final int END = 180;      // 9 Sekunden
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
        int cy = height / 2;
        double max = Math.hypot(cx, cy);
        Random random = new Random(7);

        graphics.pose().pushMatrix();
        // Beben: erst leicht, beim Einschlag heftig.
        float shake = time < IMPACT ? 4.0F * time / IMPACT : Math.max(0.0F, 14.0F - (time - IMPACT) * 0.3F);
        graphics.pose().translate((float) Math.sin(time * 2.7) * shake, (float) Math.cos(time * 3.9) * shake);

        if (time < IMPACT) {
            float fall = time / IMPACT;
            // Himmel verdunkelt sich rot.
            graphics.fill(-20, -20, width + 20, height + 20, (int) (150 * fall) << 24 | 0x200000);
            double y = -80 + fall * fall * (cy + 80);
            double x = cx + (1 - fall) * cx * 0.8;
            int size = 4 + (int) (fall * 8);
            // Feuerschweif
            for (int i = 24; i > 0; i--) {
                int s = size * 4 * (25 - i) / 25 + 2;
                int tx = (int) (x + i * 7 + Math.sin(time + i) * 4);
                int ty = (int) (y - i * 9);
                int color = i < 7 ? 0xFFFFE070 : i < 15 ? 0xE0FF7A10 : 0x90A01000;
                graphics.fill(tx - s, ty - s, tx + s, ty + s, color);
            }
            stone(graphics, (int) x, (int) y, size);
        } else {
            float since = time - IMPACT;
            float part = Math.min(1.0F, since / (BLACK - IMPACT));
            circle(graphics, cx, cy, part * part * max * 1.1, 0xFF000000);
            // Zwei Druckwellen
            ring(graphics, cx, cy, since * 14, 0xFFFFFFFF);
            ring(graphics, cx, cy, since * 9 - 20, 0xC0B060FF);
            // Risse vom Einschlag
            if (time < BLACK) {
                for (int r = 0; r < 14; r++) {
                    double angle = r * Math.PI / 7 + random.nextDouble() * 0.3;
                    double px = cx;
                    double py = cy;
                    for (int i = 0; i < Math.min(50, since * 3); i++) {
                        angle += random.nextDouble() * 0.6 - 0.3;
                        px += Math.cos(angle) * 6;
                        py += Math.sin(angle) * 6;
                        graphics.fill((int) px - 2, (int) py - 2, (int) px + 2, (int) py + 2, 0xFF000000);
                    }
                }
            }
            // Trümmer
            for (int i = 0; i < 90; i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double speed = 3 + random.nextDouble() * 9;
                int px = (int) (cx + Math.cos(angle) * speed * since);
                int py = (int) (cy + Math.sin(angle) * speed * since + 0.12 * since * since);
                int s = 2 + random.nextInt(6);
                int grey = 60 + random.nextInt(120);
                graphics.fill(px - s, py - s, px + s, py + s, 0xFF000000 | grey * 0x010101);
            }
            // Weißer Blitz beim Aufprall
            if (since < 12) {
                graphics.fill(-20, -20, width + 20, height + 20, (int) (255 * (1 - since / 12)) << 24 | 0xFFFFFF);
            }
        }
        graphics.pose().popMatrix();

        if (time > BLACK) {
            // Augen öffnen sich in der Dunkelheit.
            for (int i = 0; i < 12; i++) {
                int ex = random.nextInt(Math.max(1, width - 20)) + 10;
                int ey = random.nextInt(Math.max(1, height - 20)) + 10;
                if (time < BLACK + 5 + i * 4 || (ticks + i * 11) % 30 < 3) continue;
                graphics.fill(ex - 5, ey, ex - 2, ey + 3, 0xFFFFFFFF);
                graphics.fill(ex + 2, ey, ex + 5, ey + 3, 0xFFFFFFFF);
            }
            float grow = Math.min(1.0F, (time - BLACK) / 20);
            float scale = 7.0F - 3.0F * grow;
            graphics.pose().pushMatrix();
            graphics.pose().translate(cx, cy);
            graphics.pose().scale(scale);
            graphics.centeredText(font, "BLOCKVOID", 0, -10, (int) (255 * grow) << 24 | 0xFFFFFF);
            graphics.pose().popMatrix();
            if (time > BLACK + 30) {
                graphics.centeredText(font, "Finde das Licht...", cx, cy + 30, 0xFFAAAAAA);
            }
        }
        // Kinobalken
        int bar = (int) (Math.min(1.0F, time / 20) * height / 9);
        graphics.fill(0, 0, width, bar, 0xFF000000);
        graphics.fill(0, height - bar, width, height, 0xFF000000);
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

    // Ein Stein aus 8 x 8 Pixeln, Mitte bei x/y.
    private void stone(GuiGraphicsExtractor graphics, int cx, int cy, int size) {
        int[] shades = {0xFF4B4B4B, 0xFF6F6F6F, 0xFF8F8F8F, 0xFF5A5A5A};
        for (int x = 0; x < 8; x++)
            for (int y = 0; y < 8; y++)
                graphics.fill(cx + (x - 4) * size, cy + (y - 4) * size, cx + (x - 3) * size, cy + (y - 3) * size,
                        shades[(x * 7 + y * 3 + x * y) % 4]);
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
