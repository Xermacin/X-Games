package de.blockspiel;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SpoilerScreen extends Screen {
    SpoilerScreen() {
        super(Component.literal("Spoiler?"));
    }

    @Override
    protected void init() {
        Component head = Component.literal("✦ BLOCKSPIEL ✦").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        int w = font.width(head);
        addRenderableWidget(new StringWidget(width / 2 - w / 2, height / 2 - 50, w, 12, head, font));
        add("Spoilers", true, -24);
        add("No Spoilers", false, 2);
    }

    private void add(String label, boolean value, int offset) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            GameScreen.spoilers = value;
            minecraft.gui.setScreen(new GameScreen());
        }).bounds(width / 2 - 120, height / 2 + offset, 240, 20).build());
    }
}
