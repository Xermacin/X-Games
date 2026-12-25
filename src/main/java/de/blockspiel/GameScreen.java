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

    private static final int ENTRIES = 8;   // 5 Spiele + 3 x Coming Soon
    private int scroll;

    private static final int VISIBLE = 5;   // so viele Spiele sieht man gleichzeitig
    private static final int HEADER = 42;   // Platz für die Überschrift
    private boolean dragging;

    @Override
    protected void init() {
        scroll = Math.max(0, Math.min(scroll, ENTRIES - VISIBLE));
        for (int row = 0; row < VISIBLE; row++) {
            int offset = top() + row * rowHeight() - height / 2;
            switch (scroll + row) {
                case 0 -> game("⚔  BLOCKGAME", ChatFormatting.GREEN, "Meide den geheimen Block",
                        "Berühr ihn nicht, sonst wird er gelöscht.", "", offset);
                case 1 -> game("⚒  BLOCKRUN", ChatFormatting.AQUA, "Crafte gegen die Zeit",
                        "Zu langsam: Block weg und Slot gesperrt.", "run ", offset);
                case 2 -> game("☠  BLOCKVOID", ChatFormatting.LIGHT_PURPLE, "Finde Blöcke in der Dunkelheit",
                        "Alles ist dunkel und schwarz-weiß. Nur Licht hilft.", "void ", offset);
                case 3 -> game("☣  BLOCKHUNT", ChatFormatting.RED, "Er kommt. Immer.",
                        "Eine Berührung und du bist tot.", "hunt ", offset);
                case 4 -> game("⌨  BLOCKDIGITAL", ChatFormatting.DARK_GREEN, "Finde den Quellblock",
                        "Jeder Quellblock führt in eine neue Dimension.", "digi ", offset);
                default -> soon(offset);
            }
        }
    }

    // Große Zeilen, das ganze Menü sitzt in der Mitte des Bildschirms.
    private int rowHeight() {
        return Math.max(22, Math.min(44, (height - HEADER - 12) / VISIBLE));
    }

    private int top() {
        return Math.max(HEADER, (height - HEADER - VISIBLE * rowHeight()) / 2 + HEADER);
    }

    private int buttonWidth() {
        return Math.min(360, width - 50);
    }

    private int buttonHeight() {
        // Mit Erklärungen bleibt darunter Platz für die graue Zeile.
        return spoilers && rowHeight() >= 34 ? rowHeight() - 14 : rowHeight() - 4;
    }

    // Scrollbalken rechts neben den Knöpfen.
    private int barX() {
        return width / 2 + buttonWidth() / 2 + 6;
    }

    private int barHeight() {
        return (VISIBLE - 1) * rowHeight() + buttonHeight();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        // Große Überschrift direkt über der Liste.
        graphics.pose().pushMatrix();
        graphics.pose().translate(width / 2.0F, top() - 36);
        graphics.pose().scale(2.0F);
        graphics.centeredText(font, "✦ BLOCKSPIEL ✦", 0, 0, 0xFFFFAA00);
        graphics.pose().popMatrix();
        graphics.centeredText(font, "Wähle dein Spiel", width / 2, top() - 14, 0xFFAAAAAA);
        int thumb = barHeight() * VISIBLE / ENTRIES;
        int y = top() + (barHeight() - thumb) * scroll / (ENTRIES - VISIBLE);
        graphics.fill(barX(), top(), barX() + 6, top() + barHeight(), 0xFF000000);
        graphics.fill(barX(), y, barX() + 6, y + thumb, 0xFFC0C0C0);
    }

    private void scrollTo(double mouseY) {
        int thumb = barHeight() * VISIBLE / ENTRIES;
        double part = (mouseY - top() - thumb / 2.0) / (barHeight() - thumb);
        int next = (int) Math.round(Math.max(0, Math.min(1, part)) * (ENTRIES - VISIBLE));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        dragging = event.x() >= barX() - 2 && event.x() <= barX() + 8
                && event.y() >= top() && event.y() <= top() + barHeight();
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
                .bounds(width / 2 - buttonWidth() / 2, height / 2 + offset, buttonWidth(), buttonHeight()).build());
        button.active = false;
    }

    private void game(String name, ChatFormatting color, String line, String tip, String prefix, int offset) {
        Button button = addRenderableWidget(Button.builder(Component.literal(name).withStyle(color, ChatFormatting.BOLD),
                        b -> minecraft.gui.setScreen(new DifficultyScreen(prefix)))
                .bounds(width / 2 - buttonWidth() / 2, height / 2 + offset, buttonWidth(), buttonHeight()).build());
        if (!spoilers) return;
        button.setTooltip(Tooltip.create(Component.literal(tip)));
        if (rowHeight() >= 34)
            text(Component.literal(line).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), offset + buttonHeight() + 2);
    }

    // Zentrierter Text.
    private void text(Component component, int offset) {
        int w = font.width(component);
        addRenderableWidget(new StringWidget(width / 2 - w / 2, height / 2 + offset, w, 12, component, font));
    }
}
