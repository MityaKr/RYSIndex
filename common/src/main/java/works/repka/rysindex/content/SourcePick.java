package works.repka.rysindex.content;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.Stack;

/**
 * Какую стопку игрока перенос рецепта берёт первой. Обычный рецепт сжигает чары и имя вместе с предметом, а сервер такой
 * предмет принимает, поэтому, как книга рецептов игры (StackedContents.accountSimpleStack), сами их не берём.
 */
final class SourcePick {
    /** Не подходит или брать без игрока нельзя. */
    static final int NO = -1;
    /** Ровно то, что просит рецепт. */
    static final int EXACT = 0;
    /** Тот же предмет, но повреждённый, заряженный, с содержимым: берётся, когда чистого нет. */
    static final int ALTERED = 1;
    /** Зачарованный или названный там, где он не пропадёт: последним. */
    static final int SPECIAL = 2;

    private SourcePick() {}

    /**
     * Очередь стопки для ячейки: чем меньше, тем раньше.
     *
     * @param carries результат перенимает чары и имя этого входа (основа в столе кузнеца)
     */
    static int rank(Ing ing, ItemStack stack, boolean carries) {
        if (stack.isEmpty()) return NO;
        boolean fits = false, asked = false;
        for (Stack o : ing.options) {
            if (o.key() != stack.getItem()) continue;
            if (ItemStack.isSameItemSameComponents(o.item(), stack)) return EXACT;
            fits = true;
            asked |= special(o.item());
        }
        if (!fits) return NO;
        if (!special(stack) || asked) return ALTERED;
        return carries || ing.kept ? SPECIAL : NO;
    }

    /** Предмет подходит рецепту, даже если сами мы его не возьмём. */
    static boolean fits(Ing ing, ItemStack stack) {
        if (stack.isEmpty()) return false;
        for (Stack o : ing.options) if (o.key() == stack.getItem()) return true;
        return false;
    }

    private static boolean special(ItemStack stack) {
        return stack.isEnchanted() || stack.has(DataComponents.CUSTOM_NAME);
    }
}
