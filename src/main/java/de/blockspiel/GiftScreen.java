package de.blockspiel;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

// Szene: der goldene Schattenjäger übergibt das Schwert.
public class GiftScreen extends Screen {
    private static final String[] LINES = {
            "Hab keine Angst...",
            "Ich bin der Voidfresser. Versagst du, jage ich dich.",
            "Nimm dieses Schwert. Es ist nicht wie andere.",
            "Nur damit kannst du mich aufhalten."};
    private int ticks;

    GiftScreen() {
        super(Component.literal("Das Schattenschwert"));
    }

    @Override
    public void tick() {
        if (++ticks >= 14 * 20) onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        float time = ticks + a;
        graphics.fill(0, 0, width, height, 0xFF120A1E);
        int bar = (int) (Math.min(1.0F, time / 20) * height / 7);
        graphics.fill(0, 0, width, bar, 0xFF000000);
        graphics.fill(0, height - bar, width, height, 0xFF000000);

        // Jeder Satz wird Buchstabe für Buchstabe geschrieben (3,5 Sekunden pro Satz).
        int index = Math.min(LINES.length - 1, ticks / 70);
        String line = LINES[index];
        int shown = Math.min(line.length(), ticks - index * 70);
        graphics.centeredText(font, line.substring(0, shown), width / 2, height - bar / 2 - 4, 0xFFFFD700);

        // Der Voidfresser, golden umrandet, in der Mitte bzw. links, sobald das Schwert kommt.
        float near = Math.max(0, Math.min(1.0F, (time - 140) / 80));
        int cell = Math.max(2, height / 60);
        int cx = width / 2 - (int) (near * width / 5);
        int cy = height / 2 + (int) (Math.sin(time / 9) * 3);
        for (int y = -17; y <= 17; y++)
            for (int x = -22; x <= 22; x++) {
                int color = fresser(x, y);
                if (color != 0)
                    graphics.fill(cx + x * cell, cy + y * cell, cx + (x + 1) * cell, cy + (y + 1) * cell, color);
            }

        // Beim dritten Satz schwebt das Schwert heran.
        if (time > 140) {
            int size = Math.max(2, (int) (near * height / 40));
            int left = width / 2 + width / 5 - 8 * size;
            int top = height / 2 - 8 * size + (int) (Math.sin(time / 6) * 4);
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++) {
                    int color = pixel(x, y);
                    if (color == 0 && (pixel(x + 1, y) != 0 || pixel(x - 1, y) != 0
                            || pixel(x, y + 1) != 0 || pixel(x, y - 1) != 0)) color = 0xFFFFC81E;
                    if (color != 0)
                        graphics.fill(left + x * size, top + y * size, left + (x + 1) * size,
                                top + (y + 1) * size, color);
                }
        }
    }

    // Ein riesiger Kopf mit Hörnern, vielen Augen und einem Maul, darunter ein zerfetzter Körper.
    private static int fresser(int x, int y) {
        if (inside(x, y)) {
            if (Math.abs(x) <= 8 && y >= 0 && y <= 5)
                return (y <= 1 && x % 3 == 0) || (y >= 4 && x % 3 != 0 && x % 2 == 0) ? 0xFFFFFFFF : 0xFF5A0078;
            int ax = Math.abs(x);
            if (ax >= 4 && ax <= 6 && y >= -7 && y <= -6 || ax >= 1 && ax <= 2 && y == -10
                    || ax == 8 && y == -3) return 0xFFFFFFFF;
            return 0xFF07040C;
        }
        for (int dx = -1; dx <= 1; dx++)
            for (int dy = -1; dy <= 1; dy++)
                if (inside(x + dx, y + dy)) return 0xFFFFC81E;
        return 0;
    }

    private static boolean inside(int x, int y) {
        boolean head = x * x / 121.0 + (y + 3) * (y + 3) / 100.0 <= 1;
        boolean horn = y >= -16 && y <= -9 && Math.abs(Math.abs(x) - (-y - 4)) <= (y + 16) / 3;
        // Sechs geknickte Beine.
        int ax = Math.abs(x);
        boolean legs = leg(ax, y, 8, -2, 15, -12, 21, 4) || leg(ax, y, 8, 2, 17, -3, 20, 13)
                || leg(ax, y, 7, 6, 12, 5, 14, 16);
        boolean body = y > 4 && y <= 15 && Math.abs(x) <= 9 && (y < 12 || Math.floorMod(x, 4) < 2);
        return head || horn || body || legs;
    }

    // Bein über zwei Strecken: Hüfte, Knie, Fuß.
    private static boolean leg(int x, int y, int ax, int ay, int bx, int by, int cx, int cy) {
        return java.awt.geom.Line2D.ptSegDist(ax, ay, bx, by, x, y) <= 1.0
                || java.awt.geom.Line2D.ptSegDist(bx, by, cx, cy, x, y) <= 0.8;
    }

    // Gleiche Form wie die Item-Textur: zackige schwarze Klinge mit hellem Rand.
    private static int pixel(int x, int y) {
        int d = x - (15 - y);   // Abstand zur Diagonale
        int p = x + (15 - y);   // Position entlang der Diagonale
        if (p >= 11 && Math.abs(d) <= 1) return 0xFF050505;
        if (p >= 11 && p <= 28 && Math.abs(d) == 2 && p % 4 < 2) return 0xFFFFFFFF;
        if (p >= 9 && p < 11 && Math.abs(d) <= 5) return 0xFF909090;
        if (p >= 2 && p < 9 && Math.abs(d) <= 1) return 0xFF303030;
        return 0;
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
