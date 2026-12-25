package works.repka.rysindex.runtime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.Nullable;
import works.repka.ryscore.rate.RateSource;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.model.Stack;

/**
 * Что рецепт на самом деле берёт. У обычного рецепта это его входы. Машина, которая сама знает свой темп
 * ({@link RateSource}), отвечает точнее, чем её карточка: у потока карточка показывает одну штуку предмета рядом с
 * минутным объёмом жидкости. Отсюда дерево берёт те же числа, что и калькулятор темпа, а присадка, без которой процесс
 * идёт, во входы не попадает.
 */
final class Takes {
    /** Вход: {@code kept}, если он нужен один на весь заказ; {@code flow} сколько уходит в минуту, если рецепт это поток. */
    record Take(Ing ing, boolean kept, double flow) {}

    final List<Take> list;
    /** Числа берутся из темпа машины, а не из карточки. */
    final boolean flowing;
    /** Темп машины без модулей и присадок или null. */
    @Nullable
    final RateSource.Result rate;

    private Takes(List<Take> list, boolean flowing, @Nullable RateSource.Result rate) {
        this.list = list;
        this.flowing = flowing;
        this.rate = rate;
    }

    /** Все нужные входы, без присадок. */
    List<Ing> inputs() {
        return list.stream().map(Take::ing).toList();
    }

    /**
     * Машина делает ресурс, не беря ни предметов, ни жидкостей: на вращении, энергии, мане. Верим только тому, кто сам
     * отдаёт темп ({@link RateSource}, машины семьи): у остальных пустые входы это бесплатный генератор или раскладка,
     * которую мы не смогли прочесть. Темп называет вход, которого на карточке нет: тоже не верим. Машина, которая не берёт
     * совсем ничего (последний цикл обломка), это разовая находка, а не рецепт.
     */
    boolean poweredOnly(RecipeView recipe, Object key) {
        if (rate == null || !list.isEmpty()) return false;
        if (!(rate.rotation() > 0) && !(rate.energy() > 0) && !recipe.takesUnseen()) return false;
        for (RateSource.Flow f : rate.ins()) if (!f.boost()) return false;
        for (RateSource.Flow f : rate.outs()) if (f.perMinute() > 0 && key.equals(key(f))) return true;
        return false;
    }

    /** Сколько ресурса выходит в минуту у потока; 0, если числа берутся из карточки. */
    double out(Object key) {
        if (!flowing || rate == null) return 0;
        double sum = 0;
        for (RateSource.Flow f : rate.outs()) if (key.equals(key(f))) sum += f.average();
        return sum;
    }

    static Takes of(RecipeView recipe, List<Ing> inputs) {
        RateSource source = null;
        RateSource.Result rate = null;
        try {
            source = recipe.rateSource();
            rate = source == null ? null : source.rateAt(RateSource.Setup.plain());
        } catch (RuntimeException e) {
            // чужой источник не ломает дерево: остаются числа карточки
        }
        List<Take> out = new ArrayList<>();
        if (rate == null || rate.outs().isEmpty()) {
            for (Ing ing : inputs) if (!ing.isEmpty()) out.add(new Take(ing, ing.kept, 0));
            return new Takes(out, false, rate);
        }
        List<RateSource.Flow> left = new ArrayList<>(rate.ins());
        Set<Object> boosts = null;
        double scale = scale(recipe, rate);
        // карточка жидкостного потока и есть минута работы, а не партия: машину можно остановить на любой её доле
        boolean same = scale != 1 || !liquid(recipe, inputs);
        for (Ing ing : inputs) {
            if (ing.isEmpty()) continue;
            RateSource.Flow flow = null;
            for (RateSource.Flow f : left) if (!f.boost() && has(ing, key(f))) {
                flow = f;
                break;
            }
            if (flow != null) {
                left.remove(flow);
                double card = Math.max(1, ing.options.get(0).amount), exact = scale * flow.perMinute();
                same &= Math.abs(card - exact) <= Math.max(flow.fluid() != null ? 0.51 : 0, card * 1e-3);
                out.add(new Take(ing, false, flow.perMinute()));
                continue;
            }
            if (boosts == null) boosts = boosts(source);
            boolean boost = false;
            for (Object b : boosts) boost |= has(ing, b);
            // машина этот вход не тратит: катализатор
            if (!boost) out.add(new Take(ing, true, 0));
        }
        return new Takes(out, !same, rate);
    }

    private static boolean liquid(RecipeView recipe, List<Ing> inputs) {
        for (Stack s : recipe.outputs()) if (!s.item().isEmpty()) return false;
        for (Ing ing : inputs) if (!ing.isEmpty() && !ing.kept && !ing.options.get(0).item().isEmpty()) return false;
        return true;
    }

    /** Во сколько раз главный выход на карточке больше минутного; 0, если его на карточке нет. */
    private static double scale(RecipeView recipe, RateSource.Result rate) {
        if (rate.main() >= rate.outs().size()) return 0;
        RateSource.Flow main = rate.outs().get(rate.main());
        if (!(main.perMinute() > 0)) return 0;
        for (Stack s : recipe.outputs()) if (s.key().equals(key(main))) return Math.max(1, s.amount) / main.perMinute();
        return 0;
    }

    /** Что машина берёт присадкой: сам предмет присадки и всё, что прибавляется к расходу, когда она включена. */
    private static Set<Object> boosts(RateSource source) {
        Set<Object> out = new HashSet<>();
        for (RateSource.Boost b : source.rateBoosts()) {
            if (b.item() != null) out.add(b.item().getItem());
            try {
                for (RateSource.Flow f : source.rateAt(RateSource.Setup.builder().boost(b.id(), true).build()).ins()) {
                    if (f.boost() && key(f) != null) out.add(key(f));
                }
            } catch (RuntimeException e) {
                // остаётся предмет присадки
            }
        }
        return out;
    }

    private static boolean has(Ing ing, @Nullable Object key) {
        if (key == null) return false;
        for (Stack o : ing.options) if (o.key().equals(key)) return true;
        return false;
    }

    @Nullable
    static Object key(RateSource.Flow f) {
        return f.item() != null ? f.item().getItem() : f.fluid();
    }
}
