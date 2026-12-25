package de.blockspiel;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class GameScreen extends Screen {
    static boolean spoilers;   // nur dann gibt es Erklärungen

    GameScreen() {
        super(Component.literal("Spiel wählen"));
    }

    private static final int ENTRIES = 8;   // 4 Spiele + 4 x Coming Soon
    private int scroll;

    @Override
    protected void init() {
        text(Component.literal("✦ BLOCKSPIEL ✦").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), -88);
        text(Component.literal("Wähle dein Spiel").withStyle(ChatFormatting.GRAY), -74);
        scroll = Math.max(0, Math.min(scroll, ENTRIES - rows()));
        for (int row = 0; row < rows(); row++) {
            int offset = -56 + row * rowHeight();
            switch (scroll + row) {
                case 0 -> game("⚔  BLOCKGAME", ChatFormatting.GREEN, "Meide den geheimen Block",
                        "Berühr ihn nicht, sonst wird er gelöscht.", "", offset);
                case 1 -> game("⚒  BLOCKRUN", ChatFormatting.AQUA, "Crafte gegen die Zeit",
                        "Zu langsam: Block weg und Slot gesperrt.", "run ", offset);
                case 2 -> game("☠  BLOCKVOID", ChatFormatting.LIGHT_PURPLE, "Finde Blöcke in der Dunkelheit",
                        "Alles ist dunkel und schwarz-weiß. Nur Licht hilft.", "void ", offset);
                case 3 -> game("☣  BLOCKHUNT", ChatFormatting.RED, "Er kommt. Immer.",
                        "Eine Berührung und du bist tot.", "hunt ", offset);
                default -> soon(offset);
            }
        }
        if (scroll > 0) text(Component.literal("▲").withStyle(ChatFormatting.GRAY), -66);
        if (scroll < ENTRIES - rows())
            text(Component.literal("▼ scrollen").withStyle(ChatFormatting.GRAY), -56 + rows() * rowHeight());
    }

    private int rowHeight() {
        return spoilers ? 36 : 24;
    }

    // So viele Einträge passen gleichzeitig auf den Bildschirm.
    private int rows() {
        return Math.max(1, Math.min(4, (height / 2 + 44) / rowHeight()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        scroll += scrollY < 0 ? 1 : -1;
        rebuildWidgets();
        return true;
    }

    private void soon(int offset) {
        Button button = addRenderableWidget(Button.builder(
                        Component.literal("Coming Soon").withStyle(ChatFormatting.DARK_GRAY), b -> { })
                .bounds(width / 2 - 120, height / 2 + offset, 240, 20).build());
        button.active = false;
    }

    private void game(String name, ChatFormatting color, String line, String tip, String prefix, int offset) {
        Button button = addRenderableWidget(Button.builder(Component.literal(name).withStyle(color, ChatFormatting.BOLD),
                        b -> minecraft.gui.setScreen(new DifficultyScreen(prefix)))
                .bounds(width / 2 - 120, height / 2 + offset, 240, 20).build());
        if (!spoilers) return;
        button.setTooltip(Tooltip.create(Component.literal(tip)));
        text(Component.literal(line).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), offset + 22);
    }

    // Zentrierter Text.
    private void text(Component component, int offset) {
        int w = font.width(component);
        addRenderableWidget(new StringWidget(width / 2 - w / 2, height / 2 + offset, w, 12, component, font));
    }
}
