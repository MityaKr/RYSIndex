package works.repka.rysindex.platform;

import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

/** Тонкий слой платформы: всё, чего нет в чистом Minecraft. Реализуется модулем загрузчика. */
public interface Platform {
    boolean isModLoaded(String modId);

    /** Отображаемое имя мода по namespace; если мод не найден, возвращается namespace. */
    String modName(String namespace);

    Path configDir();

    /** Границы окна контейнера: left, top, width, height. */
    int[] screenBounds(AbstractContainerScreen<?> screen);

    @Nullable
    Slot hoveredSlot(AbstractContainerScreen<?> screen);

    /** Идентификаторы всех загруженных модов (для автодополнения @mod). */
    List<String> modIds();

    /** Загруженные моды в виде «modId:версия»: по ним узнаётся та же сборка (ключ кеша генерации руд). */
    default List<String> modVersions() {
        return modIds();
    }

    boolean isDevEnvironment();

    /** Имена наборов миксинов, изменивших класс (для диагностики: какой мод сломал чужой класс). */
    List<String> mixinsOn(String className);

    /** Иконка жидкости 16×16 с её цветом. */
    void renderFluid(net.minecraft.client.gui.GuiGraphics g, net.minecraft.world.level.material.Fluid fluid, int x, int y);

    net.minecraft.network.chat.Component fluidName(net.minecraft.world.level.material.Fluid fluid);

    /** Мод, добавивший предмет (может отличаться от namespace, если мод выдаёт его за себя). */
    default String itemModId(net.minecraft.world.item.ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
    }

    /** Подсказка предмета готовыми строками, но с самим предметом для события сбора подсказки (рамки и цвета модов). */
    default void renderItemTooltip(net.minecraft.client.gui.GuiGraphics g, List<net.minecraft.network.chat.Component> lines,
                                   net.minecraft.world.item.ItemStack stack, int mouseX, int mouseY) {
        g.renderTooltip(net.minecraft.client.Minecraft.getInstance().font, lines, stack.getTooltipImage(), mouseX, mouseY);
    }

    /** Количество в стеке жидкости загрузчика (в миллибакетах); для чужого объекта возвращает ведро. */
    long fluidAmount(Object fluidStack);

    /** Обычная жидкость без компонентов. Жидкость с компонентами (зелья Create) это отдельный ресурс на каждый набор. */
    boolean plainFluid(Object fluidStack);

    /** Что остаётся в сетке от предмета после крафта; загрузчик спрашивает сам предмет (молот чуть изношен). */
    default net.minecraft.world.item.ItemStack craftingRemainder(net.minecraft.world.item.ItemStack stack) {
        net.minecraft.world.item.Item left = stack.getItem().getCraftingRemainingItem();
        return left == null ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(left);
    }

    /** Предмет сейчас держит эту жидкость: ведро, бак с содержимым, цистерна в виде предмета. */
    default boolean holdsFluid(net.minecraft.world.item.ItemStack container, net.minecraft.world.level.material.Fluid fluid) {
        return false;
    }

    /**
     * Подсказка из готовых строк, привязанная к предмету: события подсказки загрузчика получают этот стек,
     * а не пустой, и моды (сытость, рамки) видят, над чем подсказка.
     */
    default void renderTooltip(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.gui.Font font,
                               List<net.minecraft.network.chat.Component> lines,
                               java.util.Optional<net.minecraft.world.inventory.tooltip.TooltipComponent> image,
                               net.minecraft.world.item.ItemStack stack, int x, int y) {
        g.renderTooltip(font, lines, image, x, y);
    }

    final class Holder {
        private static Platform instance;

        private Holder() {}

        public static void set(Platform platform) {
            instance = platform;
        }
    }

    static Platform get() {
        if (Holder.instance == null) {
            throw new IllegalStateException("RYSIndex platform is not initialised");
        }
        return Holder.instance;
    }
}
