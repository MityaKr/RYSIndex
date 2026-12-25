package works.repka.rysindex.runtime;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import works.repka.ryscore.rate.RateSource;
import works.repka.rysindex.content.RateGoals;
import works.repka.rysindex.model.FluidRes;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.ItemRes;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.model.Stack;

/**
 * Калькулятор темпа в игре: рецепты выбирает дерево крафта ({@link CraftTree}, тот же выбор игрока), счёт делает
 * {@link RateModel}. Темп шага берётся по порядку: машина сама ({@code rate.RateSource} ядра: ступень, модули,
 * присадки), время рецепта из раскладки категории, темп из данных сборки ({@link RateGoals}), темп, заданный игроком.
 * Дерево собирается порциями ({@link #advance()}), пересчёт настройки идёт сразу, без нового дерева.
 */
public final class RateCalc {
    public static final double TICKS_PER_MINUTE = 1200;

    /** Единица темпа на экране. */
    public enum Unit {
        MINUTE("minute", 1), HOUR("hour", 1 / 60.0), SECOND("second", 60);

        public final String id;
        /** Сколько «в минуту» в одной единице. */
        public final double toMinute;

        Unit(String id, double toMinute) {
            this.id = id;
            this.toMinute = toMinute;
        }

        public static Unit of(@Nullable String id) {
            for (Unit u : values()) if (u.id.equals(id)) return u;
            return MINUTE;
        }
    }

    /** Всё о шаге, что знает игра: ресурс, рецепт, источник темпа и его настройка. */
    public static final class Info {
        public final Object key;
        public Stack stack;
        public @Nullable CraftTree.Node node;
        public @Nullable CraftTree.Option option;
        public @Nullable RateSource source;
        public @Nullable RateSource.Setup setup;
        public @Nullable RateSource.Result rate;
        /** Темп вручную или из данных сборки, главного выхода в минуту на машину; 0, если нет. */
        public double manual;
        public boolean manualFromData;
        /** До какой ступени команда построила машину этого шага: 0 не построена или это неизвестно. */
        public int built;
        /** У рецепта нет времени: темп можно задать вручную. */
        public boolean untimed;
        /** Время взято у станции без улучшений ({@link StationTimes}): свой темп можно поставить поверх. */
        public boolean byStation;
        /** Времени тут и не бывает: шаг делают руками на верстаке или другой мгновенной станции ({@link Handwork}). */
        public boolean byHand;
        /** Что нужно один раз, а не в минуту: пресс-форма, катализатор, инструмент. */
        public final List<Stack> kept = new ArrayList<>();

        Info(Object key, Stack stack) {
            this.key = key;
            this.stack = stack;
        }

        /** Ключ настройки шага у игрока: источник темпа или рецепт. */
        public @Nullable String prefKey() {
            if (source != null) return source.rateId().toString();
            ResourceLocation id = option == null ? null : option.recipe.id();
            return id == null ? null : "recipe:" + id;
        }
    }

    /** Запомненный вариант для сравнения. */
    public record Baseline(String label, int machines, double energy, double rotation, Map<Object, Double> outside) {}

    public final Stack target;
    private double perMinute;
    private CraftTree tree;
    private boolean ready;
    private @Nullable RateModel.Result result;
    private final Map<Object, Info> info = new LinkedHashMap<>();
    private @Nullable Baseline baseline;
    /** Наибольшее число ступеней у машин линии: 0, если ступеней ни у кого нет. */
    private int stages;
    private boolean anyModules, anyBoosts, anyBuilt;
    /** Что построено ({@link Machines#answers}), при котором посчитан итог. */
    private int built;

    public RateCalc(Stack target, double perMinute) {
        this(target, perMinute, null);
    }

    /** @param route маршрут дерева крафта: линия берёт рецепты, выбранные в дереве; null, если выбор по умолчанию */
    public RateCalc(Stack target, double perMinute, @Nullable CraftTree.Route route) {
        this.target = target.withAmount(1);
        this.perMinute = Math.max(1e-6, perMinute);
        rebuild();
        tree.apply(route);
    }

    // ---- состояние ----

    public boolean ready() {
        return ready;
    }

    public int examined() {
        return tree == null ? 0 : tree.examined();
    }

    public double perMinute() {
        return perMinute;
    }

    public @Nullable RateModel.Result result() {
        return result;
    }

    public CraftTree tree() {
        return tree;
    }

    /** Сколько шагов не посчитано: время станции неизвестно. Руками на верстаке машин не бывает, такие шаги не в счёт. */
    public int unknown() {
        RateModel.Result r = result;
        if (r == null) return 0;
        int n = 0;
        for (Object key : r.untimed) {
            Info i = info.get(key);
            if (i == null || !i.byHand) n++;
        }
        return n;
    }

    public @Nullable Info info(Object key) {
        return info.get(key);
    }

    public Iterable<Info> infos() {
        return info.values();
    }

    public int stages() {
        return stages;
    }

    public boolean anyModules() {
        return anyModules;
    }

    public boolean anyBoosts() {
        return anyBoosts;
    }

    /** Есть ли в линии построенная машина со ступенями: тогда у общей ступени есть вариант «мои». */
    public boolean anyBuilt() {
        return anyBuilt;
    }

    public @Nullable Baseline baseline() {
        return baseline;
    }

    /** Есть ли у шагов своя ступень, отличная от общей: тогда общий переключатель показывает «разные». */
    public boolean mixedStages() {
        RatePrefs p = RatePrefs.get();
        for (Info i : info.values()) {
            if (i.source == null || i.setup == null || i.rate == null) continue;
            String k = i.prefKey();
            RatePrefs.Step s = k == null ? null : p.stepOrNull(k);
            int count = Math.max(1, i.source.rateStages().size());
            if (s != null && s.stage != null && s.stage != stage(count, i.built, Machines.firstStage(i.source), null, p)) return true;
        }
        return false;
    }

    // ---- правки ----

    public void setPerMinute(double value) {
        perMinute = Math.max(1e-6, Math.min(1e9, value));
        RatePrefs.get().last.put(target.id().toString(), perMinute);
        RatePrefs.save();
        resolve();
    }

    /** Общая настройка поменялась: пересчёт без нового дерева. */
    public void resolve() {
        if (tree != null && tree.ready()) solve();
    }

    /** Выбрать другой рецепт шага: дерево пересобирается порциями. */
    public void choose(Info i, RecipeView recipe) {
        if (i.node == null) return;
        tree.choose(i.node, recipe);
        ready = false;
    }

    /** «Беру готовым» для ресурса. */
    public void setReady(Object key, boolean value) {
        Info i = info.get(key);
        if (i == null) return;
        String id = i.stack.id().toString();
        if (value) RatePrefs.get().ready.add(id);
        else RatePrefs.get().ready.remove(id);
        RatePrefs.save();
        resolve();
    }

    public boolean isReady(Object key) {
        Info i = info.get(key);
        return i != null && RatePrefs.get().ready.contains(i.stack.id().toString());
    }

    public void remember(String label) {
        RateModel.Result r = result;
        if (r == null) return;
        baseline = new Baseline(label, r.machines, r.energy, r.rotation, new LinkedHashMap<>(r.outside));
    }

    public void forget() {
        baseline = null;
    }

    // ---- расчёт ----

    private void rebuild() {
        CraftTree previous = tree;
        tree = new CraftTree(target, true);
        if (previous != null) tree.inherit(previous);
        // линия считается с нуля: запасы игрока и сеть AE2 поток не обеспечат
        tree.useInventory = false;
        tree.autocraft = false;
        tree.followStations = false;
        tree.setAmount(Math.max(1, (long) Math.ceil(perMinute)));
        ready = false;
    }

    /** Порция расчёта: не больше нескольких миллисекунд, вызывается каждый кадр. */
    public void advance() {
        if (ready) {
            // машину построили, пока окно открыто
            if (built != Machines.answers()) solve();
            return;
        }
        if (!tree.ready()) {
            tree.recompute();
            if (!tree.ready()) return;
        }
        solve();
        ready = true;
    }

    private void solve() {
        info.clear();
        built = Machines.answers();
        Map<Ing, Stack> picks = new IdentityHashMap<>();
        collect(tree.root, picks);
        stages = 0;
        anyModules = anyBoosts = anyBuilt = false;
        RatePrefs prefs = RatePrefs.get();
        Map<Object, RateModel.Proc> procs = new LinkedHashMap<>();
        for (Info i : new ArrayList<>(info.values())) {
            RateModel.Proc p = proc(i, picks, prefs);
            if (p != null) procs.put(i.key, p);
        }
        result = RateModel.solve(target.key(), perMinute, new RateModel.Book() {
            @Override
            public RateModel.Proc proc(Object key) {
                return procs.get(key);
            }

            @Override
            public boolean ready(Object key) {
                Info i = info.get(key);
                return i != null && prefs.ready.contains(i.stack.id().toString());
            }
        });
    }

    private void collect(CraftTree.Node node, Map<Ing, Stack> picks) {
        Object key = node.stack.key();
        Info i = info.computeIfAbsent(key, k -> new Info(k, node.stack));
        if (i.node == null && node.chosen() != null && !node.children.isEmpty()) {
            i.node = node;
            i.option = node.chosen();
        }
        for (CraftTree.Node c : node.children) {
            if (c.ing != null) picks.putIfAbsent(c.ing, c.stack);
            collect(c, picks);
        }
    }

    /** Вариант ингредиента, выбранный в дереве, с количеством из рецепта: у узла дерева оно всегда 1. */
    static Stack perCraft(Ing ing, @Nullable Stack pick) {
        if (pick != null) for (Stack o : ing.options) if (o.key().equals(pick.key())) return o;
        return ing.options.get(0);
    }

    private @Nullable RateModel.Proc proc(Info i, Map<Ing, Stack> picks, RatePrefs prefs) {
        CraftTree.Option option = i.option;
        if (option == null) return null;
        RecipeView recipe = option.recipe;
        RateSource source = null;
        try {
            source = recipe.rateSource();
        } catch (RuntimeException ignored) {
            // чужой источник не ломает калькулятор: шаг считается по времени рецепта
        }
        i.source = source;
        if (source != null) {
            RateModel.Proc p = fromSource(i, source, prefs);
            if (p != null) return p;
        }
        RateModel.Proc p = new RateModel.Proc(recipe);
        p.tag = recipe;
        Map<Object, Double> ins = new LinkedHashMap<>();
        for (Takes.Take take : option.takes.list) {
            Ing ing = take.ing();
            Stack s = perCraft(ing, picks.get(ing));
            if (tree.kept(i.node, option, take, s)) {
                i.kept.add(s);
                continue;
            }
            ins.merge(s.key(), (double) Math.max(1, s.amount), Double::sum);
            info.putIfAbsent(s.key(), new Info(s.key(), s));
        }
        ins.forEach(p::in);
        for (Stack out : recipe.outputs()) {
            p.out(out.key(), Math.max(1, out.amount) * (double) out.chance);
            info.putIfAbsent(out.key(), new Info(out.key(), out));
        }
        double outPer = p.out(i.key);
        if (outPer <= 0) return null;
        int ticks = recipe.ticks();
        if (ticks > 0) {
            p.perMinute = TICKS_PER_MINUTE / ticks;
            p.energy = recipe.energy() / (double) ticks;
            return p;
        }
        i.untimed = true;
        i.byHand = Handwork.is(option.category.id, option.category.stations);
        String k = i.prefKey();
        RatePrefs.Step step = k == null ? null : prefs.stepOrNull(k);
        RateGoals.Tempo data = RateGoals.tempo(recipe.id());
        if (step != null && step.manual != null && step.manual > 0) {
            i.manual = step.manual;
        } else if (data != null) {
            i.manual = data.perMinute();
            i.manualFromData = true;
        }
        if (data != null) {
            // мощность одной машины из данных сборки
            p.rotation = data.rotation();
            p.energy = data.energy();
        }
        if (i.manual > 0) {
            p.perMinute = i.manual / outPer;
            return p;
        }
        StationTimes.Time time = StationTimes.of(option.category.id);
        if (time != null) {
            i.untimed = false;
            i.byStation = true;
            p.perMinute = TICKS_PER_MINUTE / time.ticks();
            p.energy = time.energy();
        }
        return p;
    }

    private @Nullable RateModel.Proc fromSource(Info i, RateSource source, RatePrefs prefs) {
        List<RateSource.Stage> st = source.rateStages();
        int maxStage = Math.max(1, st.size());
        stages = Math.max(stages, st.size());
        if (!source.rateModules().isEmpty()) anyModules = true;
        if (!source.rateBoosts().isEmpty()) anyBoosts = true;
        String k = i.prefKey();
        RatePrefs.Step pref = k == null ? null : prefs.stepOrNull(k);
        i.built = i.option == null ? 0 : Math.max(0, Machines.built(i.option.category));
        if (i.built > 0 && !st.isEmpty()) anyBuilt = true;
        int stage = stage(maxStage, i.built, Machines.firstStage(source), pref == null ? null : pref.stage, prefs);
        RateSource.Setup best = source.rateBest(stage);
        RateSource.Setup.Builder b = RateSource.Setup.builder().stage(stage);
        if (pref != null && pref.modules != null) {
            pref.modules.forEach((id, n) -> {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                if (rl != null) b.module(rl, n);
            });
        } else if (prefs.modules) {
            best.modules().forEach(b::module);
        }
        if (pref != null && pref.boosts != null) {
            for (String id : pref.boosts) {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                if (rl != null) b.boost(rl, true);
            }
        } else if (prefs.boosts) {
            best.boosts().forEach(id -> b.boost(id, true));
        }
        RateSource.Setup setup = b.build();
        RateSource.Result r = source.rateAt(setup);
        i.setup = setup;
        i.rate = r;
        RateModel.Proc p = new RateModel.Proc(source.rateId());
        p.tag = source;
        p.perMinute = 1;
        p.energy = r.energy();
        p.rotation = r.rotation();
        for (RateSource.Flow f : r.ins()) {
            Stack s = stack(f);
            if (s == null) continue;
            p.ins.add(new RateModel.Amount(s.key(), f.average(), f.boost()));
            info.putIfAbsent(s.key(), new Info(s.key(), s));
        }
        for (RateSource.Flow f : r.outs()) {
            Stack s = stack(f);
            if (s == null) continue;
            p.out(s.key(), f.average());
            info.putIfAbsent(s.key(), new Info(s.key(), s));
        }
        return p.out(i.key) > 0 ? p : null;
    }

    /**
     * Ступень шага: своя у шага, потом общая, если её выбрал игрок, потом ступень построенной машины (не ниже той, с которой
     * открыт процесс), иначе общая по умолчанию.
     */
    static int stage(int count, int built, int first, @Nullable Integer own, RatePrefs prefs) {
        int stage = own != null ? own : prefs.stageChosen || built <= 0 ? prefs.stage : Math.max(built, first);
        return Math.max(1, Math.min(count, stage));
    }

    private static @Nullable Stack stack(RateSource.Flow f) {
        if (f.item() != null) return ItemRes.of(f.item());
        if (f.fluid() != null) return new FluidRes(f.fluid(), 1000);
        return null;
    }

    // ---- подписи ----

    /** Машина шага: предмет машины источника или станция категории. */
    public static @Nullable Stack machine(Info i) {
        if (i.source != null) {
            ItemStack m = i.source.rateMachine();
            if (!m.isEmpty()) return ItemRes.of(m);
        }
        if (i.option != null) {
            if (!i.option.category.stations.isEmpty()) return i.option.category.stations.get(0);
            return i.option.category.icon;
        }
        return null;
    }

    /**
     * Название машины шага. У машины из блоков это название категории: предмет её контроллера зовётся
     * «Контроллер: …», и в узкой колонке от имени машины оставались две буквы.
     */
    public static String machineName(Info i) {
        if (i.option != null && Machines.idOf(i.option.category.id) != null) return i.option.category.title.getString();
        Stack m = machine(i);
        if (i.source != null && m != null) return m.name().getString();
        return i.option == null ? "" : i.option.category.title.getString();
    }

    /** Ступень шага римской цифрой или пустая строка. */
    public static String stageLabel(Info i) {
        return i.setup == null ? "" : stageLabel(i, i.setup.stage());
    }

    /** Ступень, до которой построена машина шага, или пустая строка: не построена либо ступеней нет. */
    public static String builtLabel(Info i) {
        return i.built <= 0 ? "" : stageLabel(i, i.built);
    }

    private static String stageLabel(Info i, int stage) {
        if (i.source == null || i.source.rateStages().isEmpty()) return "";
        for (RateSource.Stage s : i.source.rateStages()) if (s.number() == stage) return s.name().getString();
        return Integer.toString(stage);
    }

    /** Единица ресурса в минуту: «/мин» или «мБ/мин». */
    public static String unit(Stack s) {
        return Component.translatable(s instanceof FluidRes ? "rysindex.rate.unit.mb" : "rysindex.rate.unit.pcs").getString();
    }

    /** Число для людей: тысячи через пробел, до двух знаков после запятой у малых чисел. */
    public static String num(double v) {
        boolean ru = ru();
        double a = Math.abs(v);
        int digits = a >= 100 ? 0 : a >= 10 ? 1 : 2;
        double rounded = Math.round(v * Math.pow(10, digits)) / Math.pow(10, digits);
        String s;
        if (digits == 0 || rounded == Math.rint(rounded)) {
            s = String.format(Locale.ROOT, "%,d", Math.round(rounded)).replace(",", ru ? " " : ",");
        } else {
            s = String.format(Locale.ROOT, "%,." + digits + "f", rounded).replaceAll("0+$", "").replaceAll("\\.$", "");
            s = ru ? s.replace(",", " ").replace(".", ",") : s;
        }
        return s;
    }

    private static boolean ru() {
        try {
            return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");
        } catch (Throwable t) {
            return false;
        }
    }
}
