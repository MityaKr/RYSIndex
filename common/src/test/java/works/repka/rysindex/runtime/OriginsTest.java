package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import works.repka.rysindex.content.LootContent;
import works.repka.rysindex.content.SourceView;

/** Откуда сырьё: порядок блок, моб, прочее, сундук, и никаких имён файлов. */
class OriginsTest {
    private final Origins origins = new Origins();

    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private void add(ResourceLocation category, String table, Component name) {
        origins.add(category, new SourceView(ResourceLocation.parse(table), null, false, name, List.of()));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    @Test
    void blocksThenMobsAndNoChests() {
        add(LootContent.MOBS, "minecraft:entities/zombie", Component.literal("Зомби"));
        add(LootContent.CHESTS, "minecraft:chests/simple_dungeon", Component.translatable("rysindex.loot.minecraft.chests.simple_dungeon"));
        add(LootContent.BLOCKS, "minecraft:blocks/iron_ore", Component.literal("Железная руда"));
        assertEquals("Железная руда, Зомби", origins.text());
    }

    @Test
    void chestIsTheLastResort() {
        Component dungeon = Component.translatable("rysindex.loot.minecraft.chests.simple_dungeon");
        add(LootContent.CHESTS, "minecraft:chests/simple_dungeon", dungeon);
        add(LootContent.CHESTS, "minecraft:chests/simple_dungeon", dungeon);
        assertEquals(tr("rysindex.tree.from.chests", dungeon.getString()), origins.text());
    }

    /** Имени файла игрок не видит, но источник есть: узел остаётся сырьём с пометкой. */
    @Test
    void fileNamesAreHidden() {
        add(LootContent.CHESTS, "minecraft:chests/spawn_bonus_chest", Component.translatable("rysindex.loot.minecraft.chests.spawn_bonus_chest"));
        add(LootContent.CHESTS, "somemod:chests/hidden_vault", Component.literal("Hidden Vault"));
        assertEquals(tr("rysindex.tree.from.chests.any"), origins.text());
        add(LootContent.OTHER, "somemod:gameplay/secret", Component.literal("Secret"));
        assertEquals(tr("rysindex.tree.from.other"), origins.text());
        add(LootContent.MOBS, "minecraft:entities/zombie", Component.literal("Зомби"));
        assertEquals("Зомби", origins.text());
    }

    @Test
    void threeNamesAtMost() {
        for (String s : List.of("А", "Б", "А", "В", "Г")) add(LootContent.BLOCKS, "minecraft:blocks/x", Component.literal(s));
        add(LootContent.MOBS, "minecraft:entities/zombie", Component.literal("Зомби"));
        assertEquals("А, Б, В", origins.text());
    }

    @Test
    void nothingIsEmpty() {
        assertEquals("", origins.text());
    }
}
