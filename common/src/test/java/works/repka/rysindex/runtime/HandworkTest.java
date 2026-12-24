package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import works.repka.rysindex.model.ItemRes;
import works.repka.rysindex.model.Stack;

/** Времени не бывает на верстаке и других мгновенных блоках игры; у остальных станций оно просто неизвестно. */
class HandworkTest {
    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static boolean is(String category, Item... stations) {
        return Handwork.is(ResourceLocation.parse(category), java.util.Arrays.stream(stations).map(i -> (Stack) new ItemRes(new ItemStack(i))).toList());
    }

    @Test
    void instantStations() {
        assertTrue(Handwork.is(ResourceLocation.parse("minecraft:crafting"), List.of()));
        assertTrue(is("minecraft:stonecutting"));
        assertTrue(is("minecraft:smithing"));
        assertTrue(is("minecraft:anvil", Items.ANVIL));
        assertTrue(is("somemod:shaped", Items.CRAFTING_TABLE));
    }

    /** Слово crafting в чужом id ничего не значит: у таких станций время бывает. */
    @Test
    void unknownTimeStaysUnknown() {
        assertFalse(is("create:mechanical_crafting", Items.PISTON));
        assertFalse(is("extendedcrafting:combination_crafting"));
        assertFalse(is("minecraft:brewing", Items.BREWING_STAND));
        assertFalse(is("minecraft:smelting", Items.FURNACE));
    }
}
