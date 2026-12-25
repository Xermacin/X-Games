package de.blockspiel;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class DifficultyScreen extends Screen {
    private final String prefix;

    DifficultyScreen(String prefix) {
        super(Component.literal("Schwierigkeit"));
        this.prefix = prefix;
    }

    @Override
    protected void init() {
        boolean isVoid = prefix.equals("void ");
        boolean isRun = prefix.equals("run ");
        boolean isHunt = prefix.equals("hunt ");
        boolean isDigi = prefix.equals("digi ");
        String name = isDigi ? "⌨ BLOCKDIGITAL" : isHunt ? "☣ BLOCKHUNT" : isVoid ? "☠ BLOCKVOID" : isRun ? "⚒ BLOCKRUN" : "⚔ BLOCKGAME";
        text(Component.literal(name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), -78);
        text(Component.literal("Wie schwer soll es sein?").withStyle(ChatFormatting.GRAY), -64);

        if (isDigi) {
            add("★☆☆  Einfach", ChatFormatting.GREEN, "einfach", "Kleines Feld, deutliches Signal", -46);
            add("★★☆  Mittel", ChatFormatting.YELLOW, "mittel", "Größer, Quellblock vergraben", -22);
            add("★★★  Schwer", ChatFormatting.RED, "schwer", "Riesig, tief vergraben, kein Signal", 2);
            back();
            return;
        }

        if (isHunt) {
            add("★☆☆  Einfach", ChatFormatting.GREEN, "einfach", "Er ist sehr langsam", -46);
            add("★★☆  Mittel", ChatFormatting.YELLOW, "mittel", "Er ist langsam", -22);
            add("★★★  Schwer", ChatFormatting.RED, "schwer", "Er ist schneller und gräbt schneller", 2);
            back();
            return;
        }

        add("★☆☆☆  Einfach", ChatFormatting.GREEN, "einfach",
                isVoid ? "5 Blöcke zur Auswahl" : isRun ? "10 Minuten pro Block" : "Neuer Block alle 10 Minuten", -46);
        add("★★☆☆  Mittel", ChatFormatting.YELLOW, "mittel",
                isVoid ? "10 Blöcke zur Auswahl" : isRun ? "7 Minuten pro Block" : "Neuer Block alle 7 Minuten", -22);
        add("★★★☆  Schwer", ChatFormatting.RED, "schwer",
                isVoid ? "15 Blöcke zur Auswahl" : isRun ? "5 Minuten, Herzverlust" : "Neuer Block alle 5 Minuten, Herzverlust", 2);
        add("☠☠☠☠  ULTRA HARD", ChatFormatting.DARK_RED, "ultra",
                isVoid ? "20 Blöcke zur Auswahl" : isRun ? "3 Minuten, Herzverlust" : "3 Minuten, Blöcke sammeln sich an", 26);

        back();
    }

    private void back() {
        addRenderableWidget(Button.builder(Component.literal("← Zurück"),
                        b -> minecraft.gui.setScreen(new GameScreen()))
                .bounds(width / 2 - 50, height / 2 + 58, 100, 20).build());
    }

    private void add(String label, ChatFormatting color, String command, String tip, int offset) {
        Button button = addRenderableWidget(Button.builder(Component.literal(label).withStyle(color, ChatFormatting.BOLD), b -> {
            minecraft.player.connection.sendCommand("blockspiel " + prefix + command);
            if (prefix.equals("void ")) minecraft.gui.setScreen(new FogScreen());
            else onClose();
        }).bounds(width / 2 - 120, height / 2 + offset, 240, 20).build());
        if (GameScreen.spoilers) button.setTooltip(Tooltip.create(Component.literal(tip)));
    }

    private void text(Component component, int offset) {
        int w = font.width(component);
        addRenderableWidget(new StringWidget(width / 2 - w / 2, height / 2 + offset, w, 12, component, font));
    }
}
