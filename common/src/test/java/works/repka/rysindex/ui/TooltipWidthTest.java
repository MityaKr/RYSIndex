package works.repka.rysindex.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

/** Подсказка не шире трети экрана, а перенос не теряет цвет и слова. */
class TooltipWidthTest {
    @Test
    void aThirdOfTheScreenButReadable() {
        assertEquals(320, TooltipWidth.limit(960));
        assertEquals(213, TooltipWidth.limit(640));
        // в маленьком окне треть слишком узкая
        assertEquals(TooltipWidth.MIN, TooltipWidth.limit(427));
        assertEquals(TooltipWidth.MIN, TooltipWidth.limit(320));
        // а совсем узкое окно подсказка не перерастает
        assertEquals(126, TooltipWidth.limit(150));
        assertTrue(TooltipWidth.limit(10) > 0);
    }

    /** Тем же способом строки переносит загрузчик ({@code Font.split}); шрифт заменён: шесть точек на знак. */
    @Test
    void wrappingKeepsColorsAndWords() {
        Component line = Component.literal("Плата, кремний, катушка и транзистор, запаянные в ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal("Чистой камере").withStyle(ChatFormatting.AQUA))
            .append(". Перфоратор записывает в него помеху.");
        int max = TooltipWidth.limit(640);
        List<FormattedText> rows = new StringSplitter((c, style) -> 6).splitLines(line, max, Style.EMPTY);
        assertTrue(rows.size() > 2);
        StringBuilder all = new StringBuilder(), aqua = new StringBuilder();
        for (FormattedText row : rows) {
            assertTrue(row.getString().length() * 6 <= max, row.getString());
            row.visit((style, text) -> {
                if (style.getColor() != null && style.getColor().getValue() == ChatFormatting.AQUA.getColor()) aqua.append(text);
                return Optional.empty();
            }, Style.EMPTY);
            all.append(row.getString()).append(' ');
        }
        assertEquals(line.getString().replaceAll("\\s+", ""), all.toString().replaceAll("\\s+", ""));
        assertEquals("Чистойкамере", aqua.toString().replaceAll("\\s+", ""));
    }
}
