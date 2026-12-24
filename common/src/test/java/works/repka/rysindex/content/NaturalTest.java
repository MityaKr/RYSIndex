package works.repka.rysindex.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Что из породы и руды выпадает: по таблицам добычи, без шёлкового касания и редких случайностей. */
class NaturalTest {
    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static LootData.Table table(String block, LootData.Drop... drops) {
        return new LootData.Table("minecraft:blocks/" + block, List.of(drops));
    }

    private static LootData.Drop drop(String item, float chance, String note) {
        return new LootData.Drop("minecraft:" + item, false, 1, 1, chance, note);
    }

    @Test
    void dropsOfGeneratedBlocks() {
        Map<Item, List<Block>> out = Natural.collect(List.of("minecraft:stone", "minecraft:andesite", "minecraft:gravel",
                "minecraft:nether_quartz_ore", "minecraft:infested_stone", "nomod:ore", "битая запись"),
            List.of(table("stone", drop("stone", 1, LootData.NOTE_SILK), drop("cobblestone", 1, null)),
                table("andesite", drop("andesite", 1, null)),
                table("gravel", drop("gravel", 1, LootData.NOTE_SILK), drop("flint", 0.1f, LootData.NOTE_FORTUNE), drop("gravel", 1, null)),
                table("nether_quartz_ore", drop("nether_quartz_ore", 1, LootData.NOTE_SILK), drop("quartz", 1, LootData.NOTE_FORTUNE),
                    drop("stick", 0.02f, null)),
                // не порода: диорита в жилах этой сборки нет
                table("diorite", drop("diorite", 1, null))));
        assertEquals(List.of(Blocks.STONE), out.get(Items.COBBLESTONE));
        assertEquals(List.of(), out.get(Items.ANDESITE));
        assertEquals(List.of(), out.get(Items.GRAVEL));
        assertEquals(List.of(Blocks.GRAVEL), out.get(Items.FLINT));
        assertEquals(List.of(Blocks.NETHER_QUARTZ_ORE), out.get(Items.QUARTZ));
        for (Item no : List.of(Items.STONE, Items.NETHER_QUARTZ_ORE, Items.STICK, Items.DIORITE, Items.INFESTED_STONE)) {
            assertFalse(out.containsKey(no), no.toString());
        }
    }

    /** Таблиц добычи нет (сервер без RYSIndex): порода выпадает сама. */
    @Test
    void withoutLootTablesTheBlockDropsItself() {
        assertTrue(Natural.collect(List.of("minecraft:andesite"), List.of()).containsKey(Items.ANDESITE));
    }
}
