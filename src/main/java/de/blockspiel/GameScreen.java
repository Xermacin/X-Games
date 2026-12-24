package de.blockspiel;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class GameScreen extends Screen {
    GameScreen() {
        super(Component.literal("Spiel wählen"));
    }

    @Override
    protected void init() {
        text(Component.literal("✦ BLOCKSPIEL ✦").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), -78);
        text(Component.literal("Wähle dein Spiel").withStyle(ChatFormatting.GRAY), -64);
        game("⚔  BLOCKGAME", ChatFormatting.GREEN, "Meide den geheimen Block",
                "Berühr ihn nicht, sonst wird er gelöscht.", "", -46);
        game("⚒  BLOCKRUN", ChatFormatting.AQUA, "Crafte gegen die Zeit",
                "Zu langsam: Block weg und Slot gesperrt.", "run ", -6);
        game("☠  BLOCKVOID", ChatFormatting.LIGHT_PURPLE, "Finde Blöcke in der Dunkelheit",
                "Alles ist schwarz. Hol dir die Welt zurück.", "void ", 34);
    }

    private void game(String name, ChatFormatting color, String line, String tip, String prefix, int offset) {
        addRenderableWidget(Button.builder(Component.literal(name).withStyle(color, ChatFormatting.BOLD),
                        b -> minecraft.gui.setScreen(new DifficultyScreen(prefix)))
                .tooltip(Tooltip.create(Component.literal(tip)))
                .bounds(width / 2 - 120, height / 2 + offset, 240, 20).build());
        text(Component.literal(line).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), offset + 24);
    }

    // Zentrierter Text.
    private void text(Component component, int offset) {
        int w = font.width(component);
        addRenderableWidget(new StringWidget(width / 2 - w / 2, height / 2 + offset, w, 12, component, font));
    }
}
