package de.blockspiel;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

// Die neuen Blöcke und Items der digitalen Welt.
final class DigiContent {
    // Je Dimension 22 Blöcke (Boden, Oberfläche, 8 Erze, 12 Bausteine) und 8 Items.
    private static final String[][] BLOCKS = {
            {"matrix_boden", "matrix_oberflaeche", "matrix_null_erz", "matrix_eins_erz", "matrix_hex_erz", "matrix_vektor_erz", "matrix_proton_erz", "matrix_krypto_erz", "matrix_prisma_erz", "matrix_nano_erz", "matrix_saeule", "matrix_ziegel", "matrix_lampe", "matrix_gitter", "matrix_fliese", "matrix_kabel", "matrix_speicher", "matrix_konsole", "matrix_moos", "matrix_prisma", "matrix_rost", "matrix_monolith"},
            {"glitch_boden", "glitch_oberflaeche", "glitch_null_erz", "glitch_eins_erz", "glitch_hex_erz", "glitch_vektor_erz", "glitch_proton_erz", "glitch_krypto_erz", "glitch_prisma_erz", "glitch_nano_erz", "glitch_saeule", "glitch_ziegel", "glitch_lampe", "glitch_gitter", "glitch_fliese", "glitch_kabel", "glitch_speicher", "glitch_konsole", "glitch_moos", "glitch_prisma", "glitch_rost", "glitch_monolith"},
            {"platine_boden", "platine_oberflaeche", "platine_null_erz", "platine_eins_erz", "platine_hex_erz", "platine_vektor_erz", "platine_proton_erz", "platine_krypto_erz", "platine_prisma_erz", "platine_nano_erz", "platine_saeule", "platine_ziegel", "platine_lampe", "platine_gitter", "platine_fliese", "platine_kabel", "platine_speicher", "platine_konsole", "platine_moos", "platine_prisma", "platine_rost", "platine_monolith"},
            {"firewall_boden", "firewall_oberflaeche", "firewall_null_erz", "firewall_eins_erz", "firewall_hex_erz", "firewall_vektor_erz", "firewall_proton_erz", "firewall_krypto_erz", "firewall_prisma_erz", "firewall_nano_erz", "firewall_saeule", "firewall_ziegel", "firewall_lampe", "firewall_gitter", "firewall_fliese", "firewall_kabel", "firewall_speicher", "firewall_konsole", "firewall_moos", "firewall_prisma", "firewall_rost", "firewall_monolith"},
            {"cloud_boden", "cloud_oberflaeche", "cloud_null_erz", "cloud_eins_erz", "cloud_hex_erz", "cloud_vektor_erz", "cloud_proton_erz", "cloud_krypto_erz", "cloud_prisma_erz", "cloud_nano_erz", "cloud_saeule", "cloud_ziegel", "cloud_lampe", "cloud_gitter", "cloud_fliese", "cloud_kabel", "cloud_speicher", "cloud_konsole", "cloud_moos", "cloud_prisma", "cloud_rost", "cloud_monolith"}};
    private static final String[][] ITEMS = {
            {"matrix_chip", "matrix_kristall", "matrix_perle", "matrix_scheibe", "matrix_kern", "matrix_funke", "matrix_faser", "matrix_platte"},
            {"glitch_chip", "glitch_kristall", "glitch_perle", "glitch_scheibe", "glitch_kern", "glitch_funke", "glitch_faser", "glitch_platte"},
            {"platine_chip", "platine_kristall", "platine_perle", "platine_scheibe", "platine_kern", "platine_funke", "platine_faser", "platine_platte"},
            {"firewall_chip", "firewall_kristall", "firewall_perle", "firewall_scheibe", "firewall_kern", "firewall_funke", "firewall_faser", "firewall_platte"},
            {"cloud_chip", "cloud_kristall", "cloud_perle", "cloud_scheibe", "cloud_kern", "cloud_funke", "cloud_faser", "cloud_platte"}};
    static final String[] THEMES = {"Matrix", "Glitch", "Platine", "Firewall", "Cloud"};
    static final Block[][] WORLD = new Block[5][22];
    static Block source;

    static void register() {
        for (int theme = 0; theme < 5; theme++) {
            // Nummer 12 ist die Lampe, sie leuchtet.
            for (int i = 0; i < 22; i++) WORLD[theme][i] = block(BLOCKS[theme][i], i == 12 ? 14 : 0);
            for (String name : ITEMS[theme]) {
                ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.parse("blockspiel:" + name));
                Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)));
            }
        }
        source = block("quellblock", 15);
    }

    private static Block block(String name, int light) {
        Identifier id = Identifier.parse("blockspiel:" + name);
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
        Block block = Registry.register(BuiltInRegistries.BLOCK, key,
                new Block(BlockBehaviour.Properties.of().setId(key).strength(1.0F).lightLevel(state -> light)));
        ResourceKey<Item> item = ResourceKey.create(Registries.ITEM, id);
        Registry.register(BuiltInRegistries.ITEM, item,
                new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
        return block;
    }
}
