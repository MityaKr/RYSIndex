package works.repka.rysindex.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Ширина подсказок в окнах и панелях RYSIndex. Описание предмета, которое мод или сборка дали одной строкой, тянулось во
 * весь экран и закрывало рецепт. Переносит строки сам загрузчик, когда собирает подсказку: цвета, значки и картинки
 * остаются на месте. Подсказки чужих окон и инвентаря не трогаем.
 */
public final class TooltipWidth {
    /** Уже этого подсказка читается столбиком из одиночных слов. */
    static final int MIN = 180;
    /** Рамка подсказки и отступ от краёв окна. */
    private static final int EDGE = 24;

    private static int drawing;

    private TooltipWidth() {
    }

    /** Наша панель поверх чужого окна: подсказки, нарисованные внутри, тоже наши. */
    public static void ours(Runnable body) {
        drawing++;
        try {
            body.run();
        } finally {
            drawing--;
        }
    }

    /** Наибольшая ширина текста подсказки, которая рисуется сейчас, или 0, если подсказка не наша. */
    public static int current(int screenWidth) {
        Screen screen = Minecraft.getInstance().screen;
        boolean own = drawing > 0 || screen != null && screen.getClass().getName().startsWith("works.repka.rysindex.");
        return own ? limit(screenWidth) : 0;
    }

    /** Треть экрана, но не уже {@link #MIN} и не шире самого окна. */
    static int limit(int screenWidth) {
        return Math.max(1, Math.min(Math.max(screenWidth / 3, MIN), screenWidth - EDGE));
    }
}
