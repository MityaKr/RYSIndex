package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Кому отдать перенос рецепта: обработчику мода открытого окна или кликам из инвентаря. */
class TransferPolicyTest {
    private static final String TERMINAL = "org.cyclops.integratedterminals.inventory.container.ContainerTerminalStoragePart";
    private static final String BASIC = "mezz.jei.library.transfer.BasicRecipeTransferHandler";

    @Test
    void terminalUsesItsOwnHandler() {
        assertTrue(TransferPolicy.byMod(TERMINAL, "org.cyclops.integratedterminalscompat.modcompat.jei.terminalstorage.TerminalStorageRecipeTransferHandler"));
    }

    @Test
    void universalHandlerOfAModCounts() {
        assertTrue(TransferPolicy.byMod(TERMINAL, "mezz.jei.library.recipes.UniversalRecipeTransferHandlerAdapter"));
    }

    @Test
    void basicJeiHandlerStaysWithClicks() {
        assertFalse(TransferPolicy.byMod(TERMINAL, BASIC));
        assertFalse(TransferPolicy.byMod("net.minecraft.world.inventory.CraftingMenu", BASIC));
    }

    @Test
    void vanillaWindowsStayWithClicks() {
        assertFalse(TransferPolicy.byMod("net.minecraft.world.inventory.CraftingMenu", "some.mod.CraftingHandler"));
    }
}
