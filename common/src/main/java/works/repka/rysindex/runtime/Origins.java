package works.repka.rysindex.runtime;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import works.repka.rysindex.content.LootContent;
import works.repka.rysindex.content.SourceView;

/**
 * Откуда берётся сырьё, одной строкой у узла дерева. Сначала блоки, потом мобы, потом рыбалка и прочая добыча;
 * сундуки последними и только если другого нет. Таблица без перевода игроку ничего не говорит, поэтому вместо
 * её имени стоит общее слово. Есть хоть один источник, строка не пустая: по ней дерево узнаёт добычу.
 */
final class Origins {
    /** Больше имён в строку узла не влезает. */
    private static final int LIMIT = 3;
    /** Сундук у точки появления ставится раз на мир: добычей его не называем. */
    private static final String BONUS = "chests/spawn_bonus_chest";

    private final Set<String> blocks = new LinkedHashSet<>(), mobs = new LinkedHashSet<>(),
        finds = new LinkedHashSet<>(), chests = new LinkedHashSet<>();
    private boolean anyFind, anyChest;

    void add(ResourceLocation category, SourceView view) {
        if (category.equals(LootContent.BLOCKS)) name(blocks, view);
        else if (category.equals(LootContent.MOBS)) name(mobs, view);
        else if (category.equals(LootContent.CHESTS)) {
            anyChest = true;
            if (translated(view) && !view.id().getPath().equals(BONUS)) name(chests, view);
        } else {
            anyFind = true;
            if (translated(view)) name(finds, view);
        }
    }

    private static boolean translated(SourceView view) {
        return view.name().getContents() instanceof TranslatableContents;
    }

    private static void name(Set<String> to, SourceView view) {
        if (to.size() < LIMIT) to.add(view.name().getString());
    }

    /** Выпадает ли предмет с мобов, а не только из блоков, сундуков или рыбалки. */
    boolean fromMobs() {
        return !mobs.isEmpty();
    }

    /** Строка источников или пусто, если предмет нигде не выпадает. */
    String text() {
        List<String> out = new ArrayList<>(blocks);
        out.addAll(mobs);
        out.addAll(finds);
        if (!out.isEmpty()) return String.join(", ", out.subList(0, Math.min(LIMIT, out.size())));
        if (anyFind) return Component.translatable("rysindex.tree.from.other").getString();
        if (!chests.isEmpty()) return Component.translatable("rysindex.tree.from.chests", String.join(", ", chests)).getString();
        return anyChest ? Component.translatable("rysindex.tree.from.chests.any").getString() : "";
    }
}
