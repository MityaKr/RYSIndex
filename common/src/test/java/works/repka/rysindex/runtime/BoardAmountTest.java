package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import works.repka.rysindex.model.ItemRes;

/** Дерево предмета с целью ×16 открывается на 16: с ×1 кнопка «Обновить цель» снижала её до одного. */
class BoardAmountTest {
    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void theGoalGivesTheAmount() {
        Board.Goal goal = new Board.Goal(new ItemRes(new ItemStack(Items.COMPARATOR)), 16);
        assertEquals(16, Board.amount(0, goal));
        assertEquals(3, Board.amount(3, goal));
        assertEquals(1, Board.amount(0, null));
    }
}
