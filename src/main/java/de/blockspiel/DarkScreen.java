package de.blockspiel;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

// Start von Blockvoid: ein Stein fällt, vom Einschlag aus wird die Welt schwarz.
public class DarkScreen extends Screen {
    private static final int FALL = 30;    // Ticks bis zum Einschlag
    private static final int SPREAD = 40;  // Ticks, bis alles schwarz ist
    private static final int END = FALL + SPREAD + 10;
    private int ticks;

    DarkScreen() {
        super(Component.literal("Blockvoid"));
    }

    @Override
    public void tick() {
        if (++ticks >= END) onClose();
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
        if (time > FALL) {
            float part = Math.min(1.0F, (time - FALL) / SPREAD);
            double radius = part * part * Math.hypot(cx, cy) * 1.05;
            // Schwarzer Kreis aus waagerechten Streifen.
            for (int y = 0; y < height; y += 2) {
                double dy = y + 1 - cy;
                if (Math.abs(dy) >= radius) continue;
                int half = (int) Math.ceil(Math.sqrt(radius * radius - dy * dy));
                graphics.fill(cx - half, y, cx + half, y + 2, 0xFF000000);
            }
        }
        if (time < FALL + SPREAD / 2) {
            float fall = Math.min(1.0F, time / FALL);
            stone(graphics, cx - 24, (int) (-48 + fall * fall * (cy - 24 + 48)));
        }
    }

    // Ein Stein aus 8 x 8 Pixeln.
    private void stone(GuiGraphicsExtractor graphics, int left, int top) {
        int[] shades = {0xFF6B6B6B, 0xFF7F7F7F, 0xFF8F8F8F, 0xFF747474};
        for (int x = 0; x < 8; x++)
            for (int y = 0; y < 8; y++)
                graphics.fill(left + x * 6, top + y * 6, left + x * 6 + 6, top + y * 6 + 6,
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
