package de.blockspiel;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class GameScreen extends Screen {
    GameScreen() {
        super(Component.literal("Spiel wählen"));
    }

    @Override
    protected void init() {
        add("Blockgame", "", -25);
        add("Blockrun", "run ", 5);
        addRenderableWidget(Button.builder(Component.literal("Blockvoid"), b -> {
            minecraft.player.connection.sendCommand("blockspiel void");
            onClose();
        }).bounds(width / 2 - 100, height / 2 + 35, 200, 20).build());
    }

    private void add(String label, String prefix, int offset) {
        addRenderableWidget(Button.builder(Component.literal(label),
                b -> minecraft.gui.setScreen(new DifficultyScreen(prefix)))
                .bounds(width / 2 - 100, height / 2 + offset, 200, 20).build());
    }
}
