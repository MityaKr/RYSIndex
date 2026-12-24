package works.repka.rysindex.runtime;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import works.repka.ryscore.builds.ClientBuilds;
import works.repka.ryscore.rate.RateSource;
import works.repka.rysindex.model.Category;
import works.repka.rysindex.model.RecipeView;

/**
 * Машины из блоков, о которых мод построек рассказал ядру ({@link ClientBuilds}): построила ли команда машину этой
 * категории и до какой ступени. Категория машины узнаётся по id, как его даёт RYSMachines:
 * {@code <мод>:machine/<ns>/<путь>} это постройка {@code <ns>:<путь>}. Нет поставщика или такой постройки: ответ
 * «не постройка», и категория считается по обычным правилам {@link Stations}.
 */
public final class Machines {
    private static final String PREFIX = "machine/";

    /** Чего не хватает способу: постройка и ступень, с которой процесс открыт. */
    public record Need(ResourceLocation build, int stage) {}

    private Machines() {}

    /** Постройка, на которой делаются рецепты категории, или null. */
    public static @Nullable ResourceLocation build(Category category) {
        ResourceLocation id = idOf(category.id);
        return id != null && ClientBuilds.known(id) ? id : null;
    }

    /** Id постройки из id категории или null, если категория названа иначе. */
    static @Nullable ResourceLocation idOf(ResourceLocation category) {
        String path = category.getPath();
        if (!path.startsWith(PREFIX)) return null;
        int cut = path.indexOf('/', PREFIX.length());
        return cut < 0 ? null : ResourceLocation.tryBuild(path.substring(PREFIX.length(), cut), path.substring(cut + 1));
    }

    /** До какой ступени команда построила машину категории: 0 ни разу, -1 категория не постройка. */
    public static int built(Category category) {
        ResourceLocation build = build(category);
        return build == null ? -1 : ClientBuilds.builtStage(build);
    }

    /** Станция построена, ещё нет (это не «нет», а «можно построить») или null, если категория не постройка. */
    static @Nullable Stations.State state(Category category) {
        int built = built(category);
        return built < 0 ? null : built > 0 ? Stations.State.OWNED : Stations.State.UNKNOWN;
    }

    /** Что построить ради этого рецепта или null: категория не постройка или машина уже годится. */
    static @Nullable Need need(Category category, RecipeView recipe) {
        ResourceLocation build = build(category);
        if (build == null) return null;
        int built = ClientBuilds.builtStage(build);
        // последняя ступень открывает всё: источник темпа рецепта можно не спрашивать
        if (built > 0 && built >= ClientBuilds.stages(build)) return null;
        int stage = firstStage(source(recipe));
        return built >= stage ? null : new Need(build, stage);
    }

    private static @Nullable RateSource source(RecipeView recipe) {
        try {
            return recipe.rateSource();
        } catch (RuntimeException e) {
            // чужой источник не ломает дерево: ступень неизвестна, хватит первой
            return null;
        }
    }

    /** Ступень, с которой процесс открыт: первая без причины «закрыто» ({@link RateSource.Stage#locked}). */
    static int firstStage(@Nullable RateSource source) {
        if (source == null) return 1;
        int first = Integer.MAX_VALUE, last = 1;
        for (RateSource.Stage s : source.rateStages()) {
            last = Math.max(last, s.number());
            if (s.locked() == null) first = Math.min(first, s.number());
        }
        return first == Integer.MAX_VALUE ? last : first;
    }

    private static int seen;
    private static int answers;

    /** Признак того, что построено: меняется, только когда поменялись сами ответы. Без поставщика всегда 0. */
    static int answers() {
        int now = ClientBuilds.version();
        if (now != seen) {
            seen = now;
            int h = 0;
            for (ResourceLocation id : ClientBuilds.all()) h += (id.hashCode() * 31 + ClientBuilds.builtStage(id) + 1) * 31;
            answers = h;
        }
        return answers;
    }

    /** Ступень римской цифрой. */
    public static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(n);
        };
    }
}
