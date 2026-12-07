package works.repka.rysindex.runtime;

/**
 * Кто раскладывает наш рецепт в открытое окно: мод этого окна своим обработчиком переноса JEI (терминал Integrated Terminals
 * берёт предметы из сети) или мы кликами из инвентаря. Штатному обработчику JEI рецепт не отдаётся: он, как и мы, знает
 * только инвентарь, но требует JEI на сервере.
 */
public final class TransferPolicy {
    private static final String JEI = "mezz.jei.";
    /** Обёртка JEI над обработчиком мода «для всех категорий». */
    private static final String UNIVERSAL = "mezz.jei.library.recipes.UniversalRecipeTransferHandlerAdapter";

    private TransferPolicy() {}

    /** Имена классов открытого меню и обработчика, который для него нашёл JEI. */
    public static boolean byMod(String menu, String handler) {
        if (menu.startsWith("net.minecraft.")) return false;
        return handler.equals(UNIVERSAL) || !handler.startsWith(JEI);
    }
}
