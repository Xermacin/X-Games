package de.blockspiel;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

// Szene: der goldene Schattenjäger übergibt das Schwert.
public class GiftScreen extends Screen {
    private static final String[] LINES = {
            "Hab keine Angst...",
            "Die Roten jagen dich, wenn du versagst.",
            "Nimm dieses Schwert. Es ist nicht wie andere.",
            "Damit kannst du die Roten aufhalten."};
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
        int bar = (int) (Math.min(1.0F, time / 20) * height / 7);
        graphics.fill(0, 0, width, bar, 0xFF000000);
        graphics.fill(0, height - bar, width, height, 0xFF000000);

        // Jeder Satz wird Buchstabe für Buchstabe geschrieben (3,5 Sekunden pro Satz).
        int index = Math.min(LINES.length - 1, ticks / 70);
        String line = LINES[index];
        int shown = Math.min(line.length(), ticks - index * 70);
        graphics.centeredText(font, line.substring(0, shown), width / 2, height - bar / 2 - 4, 0xFFFFD700);

        // Beim dritten Satz schwebt das Schwert heran.
        if (time > 140) {
            float near = Math.min(1.0F, (time - 140) / 80);
            int size = 2 + (int) (near * near * 6);
            int left = width / 2 - 8 * size;
            int top = height / 2 - 8 * size + (int) (Math.sin(time / 6) * 4);
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++) {
                    int color = pixel(x, y);
                    if (color != 0)
                        graphics.fill(left + x * size, top + y * size, left + (x + 1) * size,
                                top + (y + 1) * size, color);
                }
        }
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
