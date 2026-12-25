package de.blockspiel;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class BlockspielClient implements ClientModInitializer {
    private int seenTask;
    private int seenDice;
    private int waiting;
    private boolean wasVoid;
    private int seenGifts;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("blockspiel", "main"));
        KeyMapping key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.blockspiel.start", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));

        KeyMapping list = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.blockspiel.list", InputConstants.Type.KEYBOARD, InputConstants.KEY_M, category));

        KeyMapping joker = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.blockspiel.joker", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Erst die Animation, danach lädt VoidPack die Dunkelheit.
            boolean isVoid = client.player != null && Blockspiel.voidActive;
            if (!isVoid) wasVoid = false;
            else if (!wasVoid && client.gui.screen() == null) {
                wasVoid = true;
                client.gui.setScreen(new DarkScreen());
            }
            if (!isVoid || wasVoid) VoidPack.tick(client);
            DarkScreen.tickMusic();
            if (client.player != null && Stalker.cutscene && client.gui.screen() == null)
                client.gui.setScreen(new CutsceneScreen());
            if (client.player != null && seenGifts != Hunter.gifts && client.gui.screen() == null) {
                seenGifts = Hunter.gifts;
                client.gui.setScreen(new GiftScreen());
            }
            // X - GAMES Ladebildschirm mit schwarzem Hintergrund.
            if (!client.options.darkMojangStudiosBackground().get()) {
                client.options.darkMojangStudiosBackground().set(true);
                client.options.save();
            }
            if (seenTask != Blockspiel.taskPopups && client.player != null && client.gui.screen() == null) {
                seenTask = Blockspiel.taskPopups;
                if (Blockspiel.taskOpen) client.gui.setScreen(new TaskScreen());
            }
            // Ging das Auswahl-Fenster verloren (z. B. durch Tod), öffnet es sich wieder.
            waiting = Blockspiel.taskOpen && client.player != null && client.gui.screen() == null ? waiting + 1 : 0;
            if (waiting > 40) {
                waiting = 0;
                client.gui.setScreen(new TaskScreen());
            }
            if (seenDice != Blockspiel.dicePopups && client.player != null && client.gui.screen() == null) {
                seenDice = Blockspiel.dicePopups;
                client.gui.setScreen(new DiceScreen());
            }
            while (list.consumeClick()) {
                if (client.player != null && client.gui.screen() == null && Blockspiel.history.size() >= 2)
                    client.gui.setScreen(new HistoryScreen(0));
            }
            while (joker.consumeClick()) {
                if (client.player != null) client.player.connection.sendCommand("blockspiel joker");
            }
            while (key.consumeClick()) {
                if (client.player == null) continue;
                if (Blockspiel.started) client.player.connection.sendCommand("blockspiel");
                else client.gui.setScreen(new SpoilerScreen());
            }
        });
    }
}
