package de.blockspiel;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class TaskScreen extends Screen {
    TaskScreen() {
        super(Component.literal("Aufgabe"));
    }

    @Override
    protected void init() {
        Component head = Component.literal("⚠ DAS SPIEL STEHT ⚠").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        Component sub = Component.literal("Wähle klug...").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
        addRenderableWidget(new StringWidget(width / 2 - font.width(head) / 2, height / 2 - 40,
                font.width(head), 12, head, font));
        addRenderableWidget(new StringWidget(width / 2 - font.width(sub) / 2, height / 2 - 24,
                font.width(sub), 12, sub, font));
        // Die Seiten werden zufällig vertauscht.
        boolean swap = Math.random() < 0.5;
        add("◆ Option 1", swap ? "wuerfel" : "aufgabe", -155);
        add("◆ Option 2", swap ? "aufgabe" : "wuerfel", -50);
        add("⌛ Option 3", "kurz", 55);
    }

    private void add(String label, String command, int offset) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            minecraft.player.connection.sendCommand("blockspiel " + command);
            onClose();
        }).bounds(width / 2 + offset, height / 2, 100, 20).build());
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
