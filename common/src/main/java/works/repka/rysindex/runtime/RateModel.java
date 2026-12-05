package works.repka.rysindex.runtime;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * Счёт калькулятора темпа без игры: спрос в минуту идёт от цели вниз по точной потребности, на каждом шаге машин
 * берётся целое вверх. Тот же счёт, что у {@code solve} в {@code gen/flows} сборки «Двигатель Разрушения»: числа
 * обязаны сходиться (тест на линии «Каркас: жар»). Побочные выходы складываются в запас линии и гасят потребность в
 * том же ресурсе (контур), остаток идёт в отходы. Ключи ресурсов любые объекты с equals (в игре это Item и Fluid).
 */
public final class RateModel {
    public static final double EPS = 1e-9;
    /** Сколько раз пересчитать линию, пока запас побочных выходов не перестанет меняться. */
    static final int PASSES = 8;
    static final int MAX_DEPTH = 40;

    private RateModel() {}

    /** Поток ресурса: на одно выполнение рецепта (у {@link Proc}) или в минуту. {@code boost}: расход присадки. */
    public record Amount(Object key, double amount, boolean boost) {
        public Amount(Object key, double amount) {
            this(key, amount, false);
        }
    }

    /**
     * Способ сделать ресурс: количества на одно выполнение и сколько выполнений в минуту даёт одна машина
     * ({@code perMinute}, 0 если темп неизвестен). Машина, которая сама знает потоки в минуту, отдаёт их как одно
     * выполнение с {@code perMinute = 1}.
     */
    public static final class Proc {
        public final Object id;
        public final List<Amount> ins = new ArrayList<>();
        public final List<Amount> outs = new ArrayList<>();
        public double perMinute;
        /** FE за тик и SU на одну машину. */
        public double energy, rotation;
        /** Что угодно для того, кто строит книгу (рецепт, настройка шага). */
        public @Nullable Object tag;

        public Proc(Object id) {
            this.id = id;
        }

        public Proc in(Object key, double amount) {
            ins.add(new Amount(key, amount));
            return this;
        }

        public Proc boost(Object key, double amount) {
            ins.add(new Amount(key, amount, true));
            return this;
        }

        public Proc out(Object key, double amount) {
            outs.add(new Amount(key, amount));
            return this;
        }

        public Proc perMinute(double crafts) {
            this.perMinute = crafts;
            return this;
        }

        public Proc power(double fePerTick, double su) {
            this.energy = fePerTick;
            this.rotation = su;
            return this;
        }

        /** Сколько ресурса {@code key} даёт одно выполнение. */
        public double out(Object key) {
            double s = 0;
            for (Amount a : outs) if (a.key.equals(key)) s += a.amount;
            return s;
        }

        public boolean timed() {
            return perMinute > EPS;
        }
    }

    /** Откуда шаг: делается рецептом, приходит снаружи, берётся готовым с другой линии, целиком закрыт контуром. */
    public enum Kind { MADE, RAW, READY, LOOP }

    /** Что линии нужно знать о ресурсах: рецепт и «беру готовым». */
    public interface Book {
        /** Рецепт ресурса или {@code null}: тогда ресурс приходит снаружи. */
        @Nullable Proc proc(Object key);

        /** Ресурс приходит с другой линии: ветка ниже не считается. */
        default boolean ready(Object key) {
            return false;
        }
    }

    /** Шаг линии: всё о ресурсе, сколько бы раз он ни встречался в дереве. */
    public static final class Step {
        public final Object key;
        public @Nullable Proc proc;
        public Kind kind = Kind.RAW;
        /** Нужно в минуту всего и сколько из этого закрыл запас побочных выходов. */
        public double need, fromPool;
        /** Выполнений рецепта в минуту. */
        public double crafts;
        /** Машин точно ({@code NaN}, если темп рецепта неизвестен), целых, загрузка. */
        public double exact = Double.NaN;
        public int machines;
        public double load;
        public double energy, rotation;

        Step(Object key) {
            this.key = key;
        }

        /** Сколько делает сам рецепт: нужно минус запас. */
        public double made() {
            return Math.max(0, need - fromPool);
        }

        public boolean counted() {
            return !Double.isNaN(exact);
        }
    }

    /** Узел дерева: доля ресурса на этом месте линии. */
    public static final class Node {
        public final Object key;
        public final double rate;
        public final Step step;
        public final List<Node> children = new ArrayList<>();
        /** Ресурс уже раскрыт выше: здесь только доля, машины и ветка у первого появления. */
        public boolean repeat;
        /** Ресурс нужен сам себе через цепочку: ветка дальше не идёт. */
        public boolean cycle;

        Node(Object key, double rate, Step step) {
            this.key = key;
            this.rate = rate;
            this.step = step;
        }
    }

    /** Итог линии. */
    public static final class Result {
        public final Object target;
        public final double demand;
        /** Шаги от цели вниз. */
        public final Map<Object, Step> steps = new LinkedHashMap<>();
        public Node root;
        public int machines;
        public double energy, rotation;
        /** Снаружи в минуту: сырьё, готовое с других линий, петли. */
        public final Map<Object, Double> outside = new LinkedHashMap<>();
        /** Контуры: ресурс, сколько дают отходы и сколько тратит линия. */
        public final Map<Object, double[]> loops = new LinkedHashMap<>();
        /** Отходы в минуту: побочные выходы, которые линия не тратит. */
        public final Map<Object, Double> waste = new LinkedHashMap<>();
        /** Шаги с рецептом без темпа: машины не посчитаны. */
        public final List<Object> untimed = new ArrayList<>();
        public int passes;

        Result(Object target, double demand) {
            this.target = target;
            this.demand = demand;
        }

        public @Nullable Step step(Object key) {
            return steps.get(key);
        }
    }

    /** Считает линию на {@code demand} ресурса {@code target} в минуту. */
    public static Result solve(Object target, double demand, Book book) {
        Result result = new Result(target, demand);
        Map<Object, Proc> procs = new HashMap<>();
        List<Object> order = new ArrayList<>();
        visit(target, book, procs, order, new HashSet<>(), new HashSet<>(), 0);
        // родители раньше детей
        List<Object> top = new ArrayList<>(order);
        java.util.Collections.reverse(top);

        Map<Object, Double> pool = Map.of();
        Map<Object, Double> need = null, taken = null, made = null, crafts = null, late = null;
        for (int pass = 0; pass < PASSES; pass++) {
            need = new LinkedHashMap<>();
            taken = new HashMap<>();
            made = new LinkedHashMap<>();
            crafts = new HashMap<>();
            late = new LinkedHashMap<>();
            Map<Object, Double> left = new HashMap<>(pool);
            Set<Object> done = new HashSet<>();
            need.put(target, demand);
            for (Object key : top) {
                done.add(key);
                double n = need.getOrDefault(key, 0.0);
                if (n <= EPS) continue;
                if (!key.equals(target)) n -= take(key, n, left, taken);
                Proc p = procs.get(key);
                double c = n / p.out(key);
                crafts.put(key, c);
                for (Amount a : p.ins) {
                    if (done.contains(a.key) && !a.key.equals(key) && procs.containsKey(a.key)) {
                        late.merge(a.key, c * a.amount, Double::sum);   // петля: шаг уже посчитан выше
                    } else if (a.key.equals(key)) {
                        late.merge(a.key, c * a.amount, Double::sum);
                    } else {
                        need.merge(a.key, c * a.amount, Double::sum);
                    }
                }
                for (Amount a : p.outs) if (!a.key.equals(key)) made.merge(a.key, c * a.amount, Double::sum);
            }
            // сырьё и готовое: сначала из запаса
            for (Map.Entry<Object, Double> e : need.entrySet()) {
                if (procs.containsKey(e.getKey()) || e.getKey().equals(target)) continue;
                take(e.getKey(), e.getValue(), left, taken);
            }
            for (Map.Entry<Object, Double> e : late.entrySet()) {
                double rest = e.getValue() - take(e.getKey(), e.getValue(), left, taken);
                e.setValue(rest);
            }
            result.passes = pass + 1;
            if (same(made, pool)) break;
            pool = made;
        }

        // шаги
        for (Object key : top) step(result, key, procs.get(key), need, taken, crafts);
        for (Map.Entry<Object, Double> e : need.entrySet()) {
            if (result.steps.containsKey(e.getKey())) continue;
            Step s = new Step(e.getKey());
            s.need = e.getValue();
            s.fromPool = taken.getOrDefault(e.getKey(), 0.0);
            s.kind = s.made() <= EPS && s.fromPool > EPS ? Kind.LOOP : book.ready(e.getKey()) ? Kind.READY : Kind.RAW;
            result.steps.put(e.getKey(), s);
            if (s.made() > EPS) result.outside.merge(e.getKey(), s.made(), Double::sum);
        }
        for (Map.Entry<Object, Double> e : late.entrySet()) {
            if (e.getValue() > EPS) result.outside.merge(e.getKey(), e.getValue(), Double::sum);
        }
        for (Step s : result.steps.values()) {
            if (s.fromPool > EPS) result.loops.put(s.key, new double[] {made.getOrDefault(s.key, 0.0), s.fromPool});
            if (s.counted()) {
                result.machines += s.machines;
                result.energy += s.energy;
                result.rotation += s.rotation;
            } else if (s.kind == Kind.MADE && s.made() > EPS) {
                result.untimed.add(s.key);
            }
        }
        for (Map.Entry<Object, Double> e : made.entrySet()) {
            double used = taken.getOrDefault(e.getKey(), 0.0);
            if (e.getValue() - used > EPS) result.waste.put(e.getKey(), e.getValue() - used);
        }
        result.root = tree(target, demand, result, procs, new HashSet<>(), new HashSet<>(), 0);
        return result;
    }

    /** Обход в глубину: порядок шагов (дети раньше родителей) и рецепты ресурсов. */
    private static void visit(Object key, Book book, Map<Object, Proc> procs, List<Object> order, Set<Object> path,
                              Set<Object> seen, int depth) {
        if (seen.contains(key) || path.contains(key) || depth > MAX_DEPTH) return;
        if (depth > 0 && book.ready(key)) return;
        Proc p = book.proc(key);
        if (p == null || p.out(key) <= EPS) return;
        procs.put(key, p);
        path.add(key);
        for (Amount a : p.ins) visit(a.key, book, procs, order, path, seen, depth + 1);
        path.remove(key);
        seen.add(key);
        order.add(key);
    }

    private static double take(Object key, double want, Map<Object, Double> left, Map<Object, Double> taken) {
        double have = left.getOrDefault(key, 0.0);
        if (have <= EPS || want <= EPS) return 0;
        double t = Math.min(have, want);
        left.put(key, have - t);
        taken.merge(key, t, Double::sum);
        return t;
    }

    private static boolean same(Map<Object, Double> a, Map<Object, Double> b) {
        if (!a.keySet().equals(b.keySet())) return false;
        for (Map.Entry<Object, Double> e : a.entrySet()) {
            double x = e.getValue(), y = b.get(e.getKey());
            if (Math.abs(x - y) > 1e-7 * Math.max(1, Math.abs(x))) return false;
        }
        return true;
    }

    private static void step(Result result, Object key, Proc p, Map<Object, Double> need, Map<Object, Double> taken,
                             Map<Object, Double> crafts) {
        Step s = new Step(key);
        s.proc = p;
        s.need = need.getOrDefault(key, 0.0);
        s.fromPool = taken.getOrDefault(key, 0.0);
        s.crafts = crafts.getOrDefault(key, 0.0);
        s.kind = s.made() <= EPS && s.fromPool > EPS ? Kind.LOOP : Kind.MADE;
        if (p.timed() && s.made() > EPS) {
            s.exact = s.crafts / p.perMinute;
            s.machines = machines(s.exact);
            s.load = s.exact / s.machines;
            s.energy = s.exact * p.energy;
            s.rotation = s.exact * p.rotation;
        } else if (p.timed()) {
            s.exact = 0;
        }
        result.steps.put(key, s);
    }

    /** Целых машин на точное число: вверх, с допуском на погрешность. */
    public static int machines(double exact) {
        return exact > EPS ? Math.max(1, (int) Math.ceil(exact - 1e-6)) : 0;
    }

    private static Node tree(Object key, double rate, Result result, Map<Object, Proc> procs, Set<Object> path,
                             Set<Object> shown, int depth) {
        Step s = result.steps.get(key);
        if (s == null) {
            s = new Step(key);
            s.need = rate;
        }
        Node n = new Node(key, rate, s);
        Proc p = procs.get(key);
        if (p == null || s.kind != Kind.MADE) return n;
        if (path.contains(key) || depth > MAX_DEPTH) {
            n.cycle = true;
            return n;
        }
        if (!shown.add(key)) {
            n.repeat = true;
            return n;
        }
        double share = s.need > EPS ? s.made() / s.need : 0;
        double c = rate * share / p.out(key);
        path.add(key);
        for (Amount a : p.ins) {
            if (a.key.equals(key)) continue;
            Node child = tree(a.key, c * a.amount, result, procs, path, shown, depth + 1);
            if (path.contains(a.key)) child.cycle = true;
            n.children.add(child);
        }
        path.remove(key);
        return n;
    }
}
