package de.blockspiel;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class DifficultyScreen extends Screen {
    private final String prefix;

    DifficultyScreen(String prefix) {
        super(Component.literal("Zeit wählen"));
        this.prefix = prefix;
    }

    @Override
    protected void init() {
        if (prefix.equals("void ")) {
            add("Einfach (5 Blöcke)", "einfach", -30);
            add("Mittel (10 Blöcke)", "mittel", 0);
            add("Schwer (15 Blöcke)", "schwer", 30);
            add("Ultra Hard (20 Blöcke)", "ultra", 60);
            return;
        }
        add("Einfach (10 Minuten)", "einfach", -30);
        add("Mittel (7 Minuten)", "mittel", 0);
        add("Schwer (5 Minuten)", "schwer", 30);
        add("Ultra Hard (3 Minuten)", "ultra", 60);
    }

    private void add(String label, String command, int offset) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            minecraft.player.connection.sendCommand("blockspiel " + prefix + command);
            onClose();
        }).bounds(width / 2 - 100, height / 2 - 10 + offset, 200, 20).build());
    }
}
