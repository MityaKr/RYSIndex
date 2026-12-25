package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.ItemRes;
import works.repka.rysindex.runtime.Ae2Terminal.State;

/** «Не хватает: Золотой лист ×2»: считаются штуки, а не ячейки. */
class SupplyTest {
    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Ing ing(Item item, int amount) {
        return Ing.of(new ItemRes(new ItemStack(item, amount)));
    }

    @Test
    void aSlotOfSeveralLacksThemAll() {
        assertArrayEquals(new long[] {2, 4}, Supply.lacking(List.of(ing(Items.GOLD_INGOT, 2), ing(Items.IRON_NUGGET, 4)),
            new State[] {State.MISSING, State.MISSING}, Map.of()));
    }

    @Test
    void whatIsThereIsTakenOff() {
        assertArrayEquals(new long[] {3}, Supply.lacking(List.of(ing(Items.IRON_NUGGET, 4)), new State[] {State.MISSING}, Map.of(Items.IRON_NUGGET, 1L)));
    }

    @Test
    void aCoveredSlotKeepsItsOwn() {
        // один слиток ушёл закрытой ячейке, второй ячейке не осталось ничего
        assertArrayEquals(new long[] {0, 1}, Supply.lacking(List.of(ing(Items.IRON_INGOT, 1), ing(Items.IRON_INGOT, 1)),
            new State[] {State.HAVE, State.MISSING}, Map.of(Items.IRON_INGOT, 1L)));
    }
}
