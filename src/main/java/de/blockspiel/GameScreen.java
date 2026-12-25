package de.blockspiel;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class GameScreen extends Screen {
    static boolean spoilers;   // nur dann gibt es Erklärungen

    GameScreen() {
        super(Component.literal("Spiel wählen"));
    }

    private static final int ENTRIES = 8;   // 4 Spiele + 4 x Coming Soon
    private int scroll;

    private static final int VISIBLE = 5;   // so viele Spiele sieht man gleichzeitig
    private static final int TOP = 38;      // hier beginnt die Liste
    private boolean dragging;

    @Override
    protected void init() {
        text(Component.literal("✦ BLOCKSPIEL ✦").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), 8 - height / 2);
        text(Component.literal("Wähle dein Spiel").withStyle(ChatFormatting.GRAY), 22 - height / 2);
        scroll = Math.max(0, Math.min(scroll, ENTRIES - VISIBLE));
        for (int row = 0; row < VISIBLE; row++) {
            int offset = TOP + row * rowHeight() - height / 2;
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
    }

    // Passt die Zeilenhöhe an, damit immer 5 Einträge auf den Bildschirm passen.
    private int rowHeight() {
        return Math.max(20, Math.min(spoilers ? 36 : 24, (height - TOP - 4) / VISIBLE));
    }

    // Scrollbalken rechts neben den Knöpfen.
    private int barX() {
        return width / 2 + 126;
    }

    private int barHeight() {
        return (VISIBLE - 1) * rowHeight() + 20;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int thumb = barHeight() * VISIBLE / ENTRIES;
        int y = TOP + (barHeight() - thumb) * scroll / (ENTRIES - VISIBLE);
        graphics.fill(barX(), TOP, barX() + 6, TOP + barHeight(), 0xFF000000);
        graphics.fill(barX(), y, barX() + 6, y + thumb, 0xFFC0C0C0);
    }

    private void scrollTo(double mouseY) {
        int thumb = barHeight() * VISIBLE / ENTRIES;
        double part = (mouseY - TOP - thumb / 2.0) / (barHeight() - thumb);
        int next = (int) Math.round(Math.max(0, Math.min(1, part)) * (ENTRIES - VISIBLE));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        dragging = event.x() >= barX() - 2 && event.x() <= barX() + 8
                && event.y() >= TOP && event.y() <= TOP + barHeight();
        if (!dragging) return super.mouseClicked(event, doubleClick);
        scrollTo(event.y());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging) return super.mouseDragged(event, dx, dy);
        scrollTo(event.y());
        return true;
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
        if (rowHeight() >= 32)
            text(Component.literal(line).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), offset + 22);
    }

    // Zentrierter Text.
    private void text(Component component, int offset) {
        int w = font.width(component);
        addRenderableWidget(new StringWidget(width / 2 - w / 2, height / 2 + offset, w, 12, component, font));
    }
}
