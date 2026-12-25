package works.repka.rysindex.runtime;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.Item;
import works.repka.rysindex.model.Category;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.model.Stack;

/**
 * Дерево крафта: что нужно сделать и добыть, чтобы получить N штук предмета.
 * Учитывает то, что уже лежит в инвентаре, и позволяет выбрать рецепт в каждом узле.
 */
public final class CraftTree {
    private static final int MAX_DEPTH = 8;
    private static final int MAX_NODES = 400;

    public static final class Option {
        public final Category category;
        public final RecipeView recipe;
        /**
         * Рецепт «обратимый» (слиток из блока, блок из слитков): по умолчанию такие не выбираются. Самородок из
         * слитка сюда не входит, см. {@link #share}.
         */
        public final boolean reversible;
        /** Мелкая доля от целого, у которого есть свой путь (самородок из слитка): обычный способ, а не обратимый. */
        public final boolean share;
        /** Изделие идёт обратно в сырьё (переплавка инструмента): по умолчанию, только если другого пути нет. */
        public final boolean recycling;
        /** Разборка в обратимой паре (блок в слитки): берётся, когда целое уже лежит у игрока и его хватает. */
        final boolean split;
        /** Перелив: тара отдаёт свою жидкость или наполняется ею. Жидкость так не добывается, она уже была. */
        public final boolean transfer;
        /** Ресурс здесь попутный: машину запускают ради другого выхода. */
        public final boolean side;
        /** Всё нужное добывается в мире. */
        final boolean fromNature;
        /** Прямая переработка того, что добыто в мире (плавка рудного железа): один вход, не верстак. */
        final boolean processing;
        /** Целое из мелочи (сера из девяти кусков): берётся, если мелочь добывается сама, а путей ближе нет. */
        final boolean packed;
        /** Металл добывают, расплавляя изделие (компас, дверь) или мелочь: слиток для того же рецепта обычнее. */
        final boolean wasteful;
        /** Что рецепт берёт: без присадок, с пометкой у того, что не тратится. */
        final Takes takes;

        Option(Candidate c, boolean reversible, boolean share, boolean split, boolean packed) {
            this(c.takes(), c.category(), c.recipe(), reversible, share, c.recycling(), split, c.transfer(), c.side(), c.fromNature(), c.processing(), c.wasteful(), packed);
        }

        private Option(Takes takes, Category category, RecipeView recipe, boolean reversible, boolean share, boolean recycling, boolean split,
                       boolean transfer, boolean side, boolean fromNature, boolean processing, boolean wasteful, boolean packed) {
            this.takes = takes;
            this.packed = packed;
            this.wasteful = wasteful;
            this.transfer = transfer;
            this.side = side;
            this.fromNature = fromNature;
            this.processing = processing;
            this.category = category;
            this.recipe = recipe;
            this.reversible = reversible;
            this.share = share;
            this.recycling = recycling;
            this.split = split;
        }

        /** Предметов и жидкостей рецепт не берёт: работает сама машина. */
        public boolean poweredOnly() {
            return takes.list.isEmpty();
        }

        /** На чём работает такая машина: вращение в SU и энергия в FE за тик, по нулю, если дело в другом. */
        public double rotation() {
            return takes.rate == null ? 0 : takes.rate.rotation();
        }

        public double energy() {
            return takes.rate == null ? 0 : takes.rate.energy();
        }

        /** Способ, который дерево и калькулятор темпа могут взять сами. */
        public boolean usual() {
            return !reversible && !recycling && !transfer && !side;
        }
    }

    public static final class Node {
        public Stack stack;
        public final Node parent;
        public final int depth;
        /** Ингредиент родительского рецепта, который закрывает этот узел. */
        public Ing ing;
        public long needed;
        public long fromInventory;
        /** Часть {@link #fromInventory}, взятая из запомненных хранилищ, а не из инвентаря. */
        public long fromStorage;
        /** Часть потребности, закрытая излишком крафта в другой ветке (палки делаются по 4, а нужно 2). */
        public long fromSurplus;
        /** Сколько раз выполнить выбранный рецепт. */
        public long crafts;
        public List<Option> options;
        /** Номер выбранного рецепта или -1: добывается как сырьё. */
        public int choice = -2;
        public final List<Node> children = new ArrayList<>();
        public boolean collapsed;
        /** Откуда берётся сырьё: названия мобов, блоков или сундуков либо «попутно» и машина, у которой это второй выход. */
        public String sources = "";
        /** Рецепт выбран, но ветка не раскрыта: дерево упёрлось в предел глубины или числа узлов. */
        public boolean truncated;
        /** Остаток не крафтится вручную: его закажет сеть AE2 (на предмет есть шаблон), ветка не раскрывается. */
        public boolean ordered;
        /**
         * В общей сумме целей: рецепт этого ресурса взят из маршрута цели выше на доске, хотя у другой цели выбран
         * другой. null, если спора не было.
         */
        @org.jetbrains.annotations.Nullable
        public Stack routeFrom;
        /** Станции выбранного рецепта у игрока нет ({@link Stations.State#MISSING}). */
        public boolean stationMissing;
        /** Выбран процесс машины, которую ещё не построили или построили до ступени ниже нужной: что построить. */
        @org.jetbrains.annotations.Nullable
        public Machines.Need toBuild;
        /** Выбрана разборка того, что лежит у игрока: при каждом пересчёте проверяется, хватает ли ещё запаса. */
        private boolean fromHand;

        Node(Stack stack, Node parent) {
            this.stack = stack;
            this.parent = parent;
            this.depth = parent == null ? 0 : parent.depth + 1;
        }

        public long remaining() {
            return Math.max(0, needed - fromInventory - fromSurplus);
        }

        public boolean satisfied() {
            return fromInventory >= needed;
        }

        public Option chosen() {
            return options == null || choice < 0 || choice >= options.size() ? null : options.get(choice);
        }

        boolean hasAncestor(Object key) {
            for (Node n = this; n != null; n = n.parent) if (n.stack.key().equals(key)) return true;
            return false;
        }
    }

    /** Выбор игрока в узле: рецепт (сам объект и его id, если он есть) или сырьё, когда оба пусты. */
    private record Pick(RecipeView recipe, String recipeId) {
        static final Pick RAW = new Pick(null, null);

        static Pick of(RecipeView recipe) {
            return new Pick(recipe, recipe.id() == null ? null : recipe.id().toString());
        }

        boolean raw() {
            return recipe == null && recipeId == null;
        }

        boolean matches(RecipeView r) {
            return r == recipe || (recipeId != null && r.id() != null && recipeId.equals(r.id().toString()));
        }

        boolean same(Pick o) {
            if (raw() || o.raw()) return raw() && o.raw();
            return recipeId != null ? recipeId.equals(o.recipeId) : recipe == o.recipe;
        }
    }

    /**
     * Маршрут: выбор рецептов по id ресурса узла и флаг «кратчайший». Переносится в калькулятор темпа, в цель на доске
     * и в новое дерево того же предмета, чтобы они считали тем же путём, что показало дерево.
     */
    public static final class Route {
        final Map<String, Pick> picks = new HashMap<>();
        boolean shortest;

        /** Маршрут, в котором в корне выбран этот рецепт. */
        public static Route root(Stack stack, RecipeView recipe) {
            Route r = new Route();
            r.picks.put(stack.id().toString(), Pick.of(recipe));
            return r;
        }

        public boolean isEmpty() {
            return picks.isEmpty() && !shortest;
        }

        public boolean sameAs(Route o) {
            if (o == null) return isEmpty();
            if (shortest != o.shortest || picks.size() != o.picks.size()) return false;
            for (Map.Entry<String, Pick> e : picks.entrySet()) {
                Pick other = o.picks.get(e.getKey());
                if (other == null || !e.getValue().same(other)) return false;
            }
            return true;
        }

        /**
         * Копия без самих объектов рецептов, только с их id (как в файле): её можно долго хранить, не удерживая
         * рецепты и рантайм JEI прошлого мира. Рецепты без id отбрасываются.
         */
        public Route withoutRecipes() {
            Route r = new Route();
            r.shortest = shortest;
            for (Map.Entry<String, Pick> e : picks.entrySet()) {
                Pick pick = e.getValue();
                if (pick.raw()) r.picks.put(e.getKey(), Pick.RAW);
                else if (pick.recipeId != null) r.picks.put(e.getKey(), new Pick(null, pick.recipeId));
            }
            return r;
        }

        /** Для файла: рецепты без id не сохраняются, сырьё записывается пустой строкой. */
        public com.google.gson.JsonObject toJson() {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            if (shortest) o.addProperty("shortest", true);
            com.google.gson.JsonObject p = new com.google.gson.JsonObject();
            for (Map.Entry<String, Pick> e : picks.entrySet()) {
                Pick pick = e.getValue();
                if (pick.raw()) p.addProperty(e.getKey(), "");
                else if (pick.recipeId != null) p.addProperty(e.getKey(), pick.recipeId);
            }
            if (p.size() > 0) o.add("picks", p);
            return o;
        }

        public static Route fromJson(com.google.gson.JsonObject o) {
            Route r = new Route();
            r.shortest = o.has("shortest") && o.get("shortest").getAsBoolean();
            if (o.has("picks")) {
                for (Map.Entry<String, com.google.gson.JsonElement> e : o.getAsJsonObject("picks").entrySet()) {
                    String id = e.getValue().getAsString();
                    r.picks.put(e.getKey(), id.isEmpty() ? Pick.RAW : new Pick(null, id));
                }
            }
            return r;
        }
    }

    /** Сырьё, которое осталось добыть: то, что уже есть в инвентаре, сюда не попадает. */
    public static final class Raw {
        public final Stack stack;
        public long need;
        /** Хотя бы часть пришла из нераскрытой ветки: у предмета есть рецепт, это не настоящее сырьё. */
        public boolean truncated;

        Raw(Stack stack) {
            this.stack = stack;
        }
    }

    /**
     * Строка итога: всё, что дерево берёт как есть (сырьё, заказ в сети, готовое из запасов), с тем, откуда оно.
     * {@code need = inventory + storage + ordered + left}.
     */
    public static final class Leaf {
        public final Stack stack;
        public long need, inventory, storage, ordered, left;
        public boolean truncated;

        Leaf(Stack stack) {
            this.stack = stack;
        }
    }

    public final Node root;
    public long amount = 1;
    public boolean useInventory = true;
    public final Map<Object, Raw> raw = new LinkedHashMap<>();
    /** Итог по всему, что дерево берёт как есть: для таблицы общей суммы целей. */
    public final Map<Object, Leaf> leaves = new LinkedHashMap<>();
    /** Дерево упёрлось в предел числа узлов: итог неполный. */
    public boolean incomplete;
    /** Что закажет сеть AE2: остаток после инвентаря и хранилищ, по предметам. */
    public final Map<Object, Raw> ordered = new LinkedHashMap<>();
    /**
     * Учитывать автокрафт AE2, если он включён в настройках ({@link Config#treeAutocraft}). Калькулятор темпа выключает:
     * он считает производство с нуля.
     */
    public boolean autocraft = true;
    /** Когда прочитаны данные «сеть сделает», по которым посчитан {@link #ordered}, мс; 0, если не учитывались. */
    public long orderedAt;
    public final Set<Category> stations = new LinkedHashSet<>();
    /** Категории выбранных рецептов, станций которых у игрока нет: «Нужны станции» в итоге. */
    public final Set<Category> missingStations = new LinkedHashSet<>();
    /**
     * Сбрасывать выбор по умолчанию в узлах, когда меняются станции игрока ({@link Stations#version}): выбор игрока
     * остаётся. Калькулятор темпа выключает: линия не должна меняться от того, что лежит под рукой.
     */
    public boolean followStations = true;
    /** Версия станций, по которой выбраны рецепты в узлах. */
    private int stationsVersion = Integer.MIN_VALUE;
    public int steps;
    /** Есть шаг, которому хватает самой машины ({@link Option#poweredOnly}): пустое «осталось добыть» не значит, что всё есть. */
    public boolean powered;
    public int maxDepth;
    /** Узлы вне раскрытых игроком веток: их общий предел MAX_NODES. */
    private int nodeCount;
    /** Узлы, раскрытые игроком: глубина под ними считается заново, а узлы считаются отдельно от остального дерева. */
    private final Set<Node> expanded = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** Сколько узлов уже обойдено под каждым раскрытым узлом: у каждой раскрытой ветки свой предел MAX_NODES / 2. */
    private final Map<Node, Integer> expandedCount = new java.util.IdentityHashMap<>();
    private Map<Object, Long> pool;
    /** Сколько из {@link #pool} лежит в инвентаре: оттуда берётся в первую очередь, остальное из хранилищ. */
    private Map<Object, Long> inventoryPool;
    /** Что сеть умеет делать, на время одного прохода: весь проход считает по одним данным. */
    private Set<Item> craftSet = Set.of();

    /** Сколько времени за один вызов можно тратить на поиск рецептов, когда дерево строится по частям. */
    private static final long SLICE_NANOS = 10_000_000L;

    /** Сигнал «время вышло, продолжим в следующем кадре». Без стека вызовов: это не ошибка. */
    private static final class Pending extends RuntimeException {
        static final Pending INSTANCE = new Pending();

        private Pending() {
            super(null, null, false, false);
        }
    }

    /** Всё дорогое про один ресурс: его рецепты и что из него делается. От места узла в дереве не зависит. */
    private record Loaded(List<Candidate> candidates, Set<Object> madeFromThis, String sources, boolean fromMobs) {}

    /** О рецепте всё, что не зависит от места узла в дереве; поля те же, что у {@link Option}. */
    private record Candidate(Category category, RecipeView recipe, Takes takes, List<Ing> inputs, boolean unpacking, boolean singleKind, boolean recycling,
                             boolean transfer, boolean side, boolean fromNature, boolean processing, boolean wasteful) {}

    /** Всё, что дерево спрашивает у игры: рецепты, запасы, станции, рецепт по умолчанию. Тесты подставляют своё. */
    static class World {
        static final World GAME = new World();

        List<Snapshot.Entry> consuming(Stack stack) {
            return Indexer.snapshot().consuming(stack);
        }

        List<Lookup.Group> producing(Stack stack) {
            return Lookup.find(stack, Lookup.Mode.RECIPES);
        }

        Map<Item, Integer> inventory() {
            return InventoryView.tracking() ? InventoryView.snapshot() : Map.of();
        }

        Map<Item, Long> storages() {
            return InventoryView.tracking() ? Storages.counts() : Map.of();
        }

        Stations.State station(Category category) {
            return Stations.state(category);
        }

        /** Что построить ради рецепта или null, см. {@link Stations#need}. */
        @org.jetbrains.annotations.Nullable
        Machines.Need need(Category category, RecipeView recipe) {
            return Stations.need(category, recipe);
        }

        /** Станция для рецепта: машина ступенью ниже нужной ещё не «есть». */
        final Stations.State station(Category category, RecipeView recipe) {
            Stations.State state = station(category);
            return state == Stations.State.OWNED && need(category, recipe) != null ? Stations.State.UNKNOWN : state;
        }

        @org.jetbrains.annotations.Nullable
        RecipeRef preferred(Stack stack) {
            return RecipeDefaults.get(stack);
        }

        /**
         * Блоки, из которых ресурс добывается в мире ({@link works.repka.rysindex.content.Natural}): пусто, если блок
         * выпадает сам, null, если так его не добыть. Воду и лаву черпают ведром.
         */
        @org.jetbrains.annotations.Nullable
        List<String> nature(Stack stack) {
            Object key = stack.key();
            if (key == net.minecraft.world.level.material.Fluids.WATER || key == net.minecraft.world.level.material.Fluids.LAVA) return List.of();
            List<net.minecraft.world.level.block.Block> from = key instanceof Item ? Indexer.snapshot().natural.get(key) : null;
            return from == null ? null : from.stream().map(b -> b.getName().getString()).distinct().limit(3).toList();
        }

        /** Держит ли предмет внутри эту жидкость или газ: по его баку, а если бака нет, по его данным. */
        boolean holds(Stack container, Stack content) {
            net.minecraft.world.item.ItemStack item = container.item();
            if (item.isEmpty()) return false;
            if (content.key() instanceof net.minecraft.world.level.material.Fluid fluid
                && works.repka.rysindex.platform.Platform.get().holdsFluid(item, fluid)) return true;
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null || item.getComponentsPatch().isEmpty()) return false;
            var ops = level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            return net.minecraft.core.component.DataComponentPatch.CODEC.encodeStart(ops, item.getComponentsPatch()).resultOrPartial()
                .map(data -> data.toString().contains('"' + content.id().toString() + '"')).orElse(false);
        }

        /** Что остаётся в сетке от предмета после крафта: бутылка от мёда, сам молот от молота. */
        net.minecraft.world.item.ItemStack remainder(Stack stack) {
            return works.repka.rysindex.platform.Platform.get().craftingRemainder(stack.item());
        }
    }

    private final World world;

    private final boolean deferred;
    private final long slice;
    private boolean ready = true;
    private long deadline;
    /** В этом вызове {@link #recompute()} уже был новый поиск. Один делается всегда, иначе счёт мог бы не сдвинуться никогда. */
    private boolean searched;
    private final Map<Object, Loaded> loaded = new HashMap<>();
    /** Выбор игрока по id ресурса: действует во всех узлах с этим ресурсом и переживает пересборку ветки. */
    private final Map<String, Pick> picks = new HashMap<>();

    /** Цель общей суммы: что, сколько и по кратчайшему ли пути. */
    private record Top(Stack stack, long amount, boolean shortest) {}

    /** Цели общей суммы по порядку доски; пусто у обычного дерева. */
    private final List<Top> tops = new ArrayList<>();
    /** Ресурсы, о маршруте которых цели спорят: id ресурса и номер цели, чей выбор взят. */
    private final Map<String, Integer> conflicts = new HashMap<>();
    /** Предел узлов: у общей суммы больше, по числу целей. */
    private final int nodeLimit;

    /** Корень общей суммы: не ресурс, а «все цели». */
    private static final class AllGoals extends Stack {
        private static final net.minecraft.resources.ResourceLocation ID = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("rysindex", "all_goals");

        @Override
        public Object key() {
            return AllGoals.class;
        }

        @Override
        public String type() {
            return "rysindex:all_goals";
        }

        @Override
        public net.minecraft.resources.ResourceLocation id() {
            return ID;
        }

        @Override
        public net.minecraft.network.chat.Component name() {
            return net.minecraft.network.chat.Component.translatable("rysindex.tree.all_goals");
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics g, int x, int y) {}

        @Override
        public List<net.minecraft.network.chat.Component> tooltipLines() {
            return List.of(name());
        }

        @Override
        public List<String> tags() {
            return List.of();
        }

        @Override
        public boolean same(Stack other) {
            return other instanceof AllGoals;
        }

        @Override
        public Stack copy() {
            AllGoals s = new AllGoals();
            s.amount = amount;
            return s;
        }
    }

    public CraftTree(Stack target) {
        this(target, false);
    }

    /**
     * @param deferred строить по частям: каждый вызов {@link #recompute()} тратит на поиск рецептов не больше
     *                 нескольких миллисекунд, и пока {@link #ready()} возвращает false, дерево показывать нельзя.
     *                 Нужно экрану, чтобы он открывался сразу, а не после поиска по всем рецептам сборки.
     */
    public CraftTree(Stack target, boolean deferred) {
        this(target, deferred, SLICE_NANOS);
        recompute();
    }

    /**
     * Дерево по частям со своим бюджетом на один вызов {@link #recompute()}. Сам конструктор ничего не считает:
     * сначала можно перенять найденное ({@link #inherit}) и задать количество, первый шаг делает вызывающий.
     */
    public CraftTree(Stack target, long sliceNanos) {
        this(target, true, sliceNanos);
        ready = false;
    }

    /** Дерево для тестов: свои рецепты и запасы, без автокрафта. Первый расчёт делает вызывающий. */
    CraftTree(Stack target, World world) {
        this.root = new Node(target.withAmount(1), null);
        this.world = world;
        this.deferred = false;
        this.slice = 0;
        this.nodeLimit = MAX_NODES;
        this.autocraft = false;
    }

    /** То же по частям, со своим бюджетом на вызов {@link #recompute()}. */
    CraftTree(Stack target, World world, long sliceNanos) {
        this.root = new Node(target.withAmount(1), null);
        this.world = world;
        this.deferred = true;
        this.slice = sliceNanos;
        this.ready = false;
        this.nodeLimit = MAX_NODES;
        this.autocraft = false;
    }

    private CraftTree(Stack target, boolean deferred, long sliceNanos) {
        this.world = World.GAME;
        this.root = new Node(target.withAmount(1), null);
        this.deferred = deferred;
        this.slice = sliceNanos;
        this.nodeLimit = MAX_NODES;
    }

    /**
     * Общая сумма по целям доски: синтетический корень, его дети это цели со своими количествами. Общий запас
     * инвентаря и хранилищ делится между ветками, общие промежуточные предметы считаются один раз. Маршруты целей
     * сливаются; если две цели выбрали для одного ресурса разные рецепты, берётся выбор цели выше на доске, а у узла
     * ставится {@link Node#routeFrom}. Строится по частям, как дерево цели: первый шаг делает вызывающий.
     */
    public CraftTree(List<Board.Goal> goals, long sliceNanos) {
        this.root = new Node(new AllGoals(), null);
        this.world = World.GAME;
        this.deferred = true;
        this.slice = sliceNanos;
        this.ready = false;
        this.nodeLimit = MAX_NODES * Math.max(1, Math.min(goals.size(), 4));
        Map<String, Integer> owner = new HashMap<>();
        for (int i = 0; i < goals.size(); i++) {
            Board.Goal goal = goals.get(i);
            Route route = goal.route;
            tops.add(new Top(goal.stack.withAmount(1), Math.max(1, Math.min(9999, goal.amount)), route != null && route.shortest));
            if (route == null) continue;
            for (Map.Entry<String, Pick> e : route.picks.entrySet()) {
                Pick known = picks.get(e.getKey());
                if (known == null) {
                    picks.put(e.getKey(), e.getValue());
                    owner.put(e.getKey(), i);
                } else if (!known.same(e.getValue())) {
                    // побеждает цель выше на доске
                    conflicts.putIfAbsent(e.getKey(), owner.get(e.getKey()));
                }
            }
        }
        root.options = List.of();
        root.choice = -1;
    }

    /** Это общая сумма целей, а не дерево одного предмета. */
    public boolean combined() {
        return !tops.isEmpty();
    }

    /** Сколько целей в общей сумме. */
    public int goalCount() {
        return tops.size();
    }

    /** Узел, который считается корнем своего дерева: сам корень или цель общей суммы. */
    private boolean isTop(Node node) {
        return node.parent == null || (node.parent == root && !tops.isEmpty());
    }

    /** Кратчайший ли путь для узла: у общей суммы флаг маршрута той цели, в чьей ветке узел. */
    private boolean shortestFor(Node node) {
        if (tops.isEmpty()) return shortest;
        Node n = node;
        while (n.parent != null && n.parent != root) n = n.parent;
        int index = root.children.indexOf(n);
        return index >= 0 && index < tops.size() ? tops.get(index).shortest() : shortest;
    }

    /** Перенимает уже найденные рецепты у другого дерева того же предмета: пересчёт идёт почти мгновенно. */
    public void inherit(CraftTree other) {
        loaded.putAll(other.loaded);
    }

    /** Дерево построено целиком и его можно показывать. */
    public boolean ready() {
        return ready;
    }

    /** Сколько разных ресурсов уже просмотрено: для индикатора загрузки. */
    public int examined() {
        return loaded.size();
    }

    /** Пересчитывает количества, распределение инвентаря и итоги. Выбор рецептов в узлах сохраняется. */
    public void recompute() {
        deadline = deferred ? System.nanoTime() + slice : 0;
        searched = false;
        try {
            compute();
            ready = true;
        } catch (Pending pending) {
            // уже найденное лежит в кэше: следующий вызов пройдёт дальше
            ready = false;
        }
    }

    private void compute() {
        raw.clear();
        ordered.clear();
        leaves.clear();
        incomplete = false;
        missingStations.clear();
        int stationsNow = Stations.version();
        if (stationsNow != stationsVersion) {
            // станции изменились: рецепты по умолчанию выбираются заново, выбор игрока лежит в picks и вернётся
            if (followStations && stationsVersion != Integer.MIN_VALUE) resetChoices();
            stationsVersion = stationsNow;
        }
        craftSet = autocraft && Config.get().treeAutocraft ? Ae2Terminal.craftableNow() : Set.of();
        orderedAt = craftSet.isEmpty() ? 0 : Ae2Terminal.craftableAt();
        stations.clear();
        powered = false;
        steps = 0;
        maxDepth = 0;
        nodeCount = 0;
        expandedCount.clear();
        pool = new HashMap<>();
        inventoryPool = new HashMap<>();
        surplus.clear();
        if (useInventory) {
            for (Map.Entry<Item, Integer> e : world.inventory().entrySet()) pool.put(e.getKey(), (long) e.getValue());
            inventoryPool.putAll(pool);
            // то, что игрок видел в хранилищах рядом, тоже считается имеющимся
            for (Map.Entry<Item, Long> e : world.storages().entrySet()) pool.merge(e.getKey(), e.getValue(), Long::sum);
        }
        root.needed = amount;
        if (!tops.isEmpty()) {
            visitGoals();
            return;
        }
        // сам целевой предмет из инвентаря не вычитаем: игрок спрашивает, как сделать ещё
        visit(root, false);
    }

    /** Узлы строятся заново с выбором по picks и правилам по умолчанию. */
    private void resetChoices() {
        if (tops.isEmpty()) root.choice = -2;
        root.children.clear();
        expanded.clear();
    }

    /** Корень общей суммы: цели по порядку доски делят один запас. */
    private void visitGoals() {
        ++nodeCount;
        root.crafts = 0;
        root.fromInventory = 0;
        List<Node> old = new ArrayList<>(root.children);
        root.children.clear();
        try {
            for (Top top : tops) {
                Node child = null;
                for (Node o : old) {
                    if (o.stack.same(top.stack())) {
                        child = o;
                        break;
                    }
                }
                if (child == null) child = new Node(top.stack(), root);
                child.needed = top.amount();
                root.children.add(child);
                // как в дереве одного предмета: саму цель из запасов не вычитаем
                visit(child, false);
            }
        } catch (Pending pending) {
            for (Node o : old) if (!root.children.contains(o)) root.children.add(o);
            throw pending;
        }
    }

    /** Излишки крафтов по ресурсу: их забирают следующие по обходу узлы с тем же ресурсом. */
    private final Map<Object, Long> surplus = new HashMap<>();

    private Leaf leaf(Node node) {
        Leaf leaf = leaves.computeIfAbsent(node.stack.key(), k -> new Leaf(node.stack));
        // закрытое излишком уже посчитано у крафта, который его дал
        leaf.need += node.needed - node.fromSurplus;
        leaf.inventory += node.fromInventory - node.fromStorage;
        leaf.storage += node.fromStorage;
        return leaf;
    }

    private void visit(Node node, boolean takeFromInventory) {
        // узлы раскрытой ветки считаются по её собственному пределу: иначе добавка ушла бы веткам выше по обходу,
        // а кликнутая осталась бы обрезанной
        Node owner = expandedOwner(node);
        boolean overBudget = owner != null ? expandedCount.merge(owner, 1, Integer::sum) >= MAX_NODES / 2 : ++nodeCount >= nodeLimit;
        maxDepth = Math.max(maxDepth, node.depth);
        Object key = node.stack.key();
        node.fromInventory = 0;
        node.fromStorage = 0;
        node.fromSurplus = 0;
        node.ordered = false;
        node.routeFrom = null;
        node.stationMissing = false;
        node.toBuild = null;
        if (takeFromInventory) {
            long have = pool.getOrDefault(key, 0L);
            long use = Math.min(have, node.needed);
            if (use > 0) {
                pool.put(key, have - use);
                node.fromInventory = use;
                // сначала то, что в инвентаре, потом запомненные хранилища
                long inInventory = inventoryPool.getOrDefault(key, 0L);
                long fromInventory = Math.min(inInventory, use);
                if (fromInventory > 0) inventoryPool.put(key, inInventory - fromInventory);
                node.fromStorage = use - fromInventory;
            }
        }
        if (!isTop(node)) {
            // излишек крафта в другой ветке: общий промежуточный предмет не крафтится второй раз
            long spare = surplus.getOrDefault(key, 0L);
            long use = Math.min(spare, node.needed - node.fromInventory);
            if (use > 0) {
                surplus.put(key, spare - use);
                node.fromSurplus = use;
            }
        }
        long remaining = node.remaining();
        if (remaining == 0) {
            node.children.clear();
            node.crafts = 0;
            if (node.fromInventory > 0) leaf(node);
            return;
        }
        // сеть делает этот предмет сама: остаток заказывается, ветка не раскрывается. Сам целевой предмет
        // раскрывается всегда: игрок спрашивает, из чего он делается
        if (!isTop(node) && key instanceof Item item && craftSet.contains(item)) {
            node.ordered = true;
            node.truncated = false;
            node.children.clear();
            node.crafts = 0;
            ordered.computeIfAbsent(key, k -> new Raw(node.stack)).need += remaining;
            leaf(node).ordered += remaining;
            return;
        }
        if (node.options == null) loadOptions(node);
        if (node.fromHand) {
            node.fromHand = false;
            node.choice = -2;
        }
        if (node.choice == -2) node.choice = initialChoice(node);
        if (!conflicts.isEmpty()) {
            Integer from = conflicts.get(node.stack.id().toString());
            if (from != null) node.routeFrom = tops.get(from).stack();
        }
        Option option = node.chosen();
        // у целей общей суммы глубина считается от них самих, а не от синтетического корня
        int base = Math.max(expandedBase(node), tops.isEmpty() ? 0 : 1);
        boolean cut = option != null && (node.depth - base >= MAX_DEPTH || overBudget);
        node.truncated = cut;
        if (cut && overBudget) incomplete = true;
        if (option == null || cut) {
            node.children.clear();
            node.crafts = 0;
            Raw r = raw.computeIfAbsent(key, k -> new Raw(node.stack));
            r.need += remaining;
            r.truncated |= cut;
            Leaf leaf = leaf(node);
            leaf.left += remaining;
            leaf.truncated |= cut;
            return;
        }
        long perCraft = 1;
        for (Stack out : option.recipe.outputs()) {
            if (out.key().equals(key)) {
                perCraft = Math.max(1, out.amount);
                break;
            }
        }
        // поток: числа карточки за разное время, поэтому расход считается по темпу машины, на сколько угодно штук точно
        double perMinute = option.takes.out(key), minutes = perMinute > 0 ? remaining / perMinute : 0;
        node.crafts = perMinute > 0 ? Math.max(1, (long) Math.ceil(minutes - 1e-6)) : (remaining + perCraft - 1) / perCraft;
        if (node.fromInventory > 0) {
            // часть взята из запасов, остальное крафтится: взятое тоже строка итога, иначе столбец «Инвентарь» его теряет
            Leaf taken = leaves.computeIfAbsent(key, k -> new Leaf(node.stack));
            taken.need += node.fromInventory;
            taken.inventory += node.fromInventory - node.fromStorage;
            taken.storage += node.fromStorage;
        }
        long extra = perMinute > 0 ? 0 : node.crafts * perCraft - remaining;
        if (extra > 0) surplus.merge(key, extra, Long::sum);
        steps++;
        powered |= option.poweredOnly();
        stations.add(option.category);
        if (world.station(option.category) == Stations.State.MISSING) {
            node.stationMissing = true;
            missingStations.add(option.category);
        } else {
            node.toBuild = world.need(option.category, option.recipe);
        }

        // одинаковые ингредиенты рецепта объединяются в один дочерний узел
        Map<Object, double[]> totals = new LinkedHashMap<>();
        // что останется после работы: молот, пресс-форма, катализатор
        Map<Object, Long> kept = new HashMap<>();
        Map<Object, Ing> ings = new HashMap<>();
        Map<Object, Stack> picks = new HashMap<>();
        for (Takes.Take take : option.takes.list) {
            Ing ing = take.ing();
            Stack pick = pick(node, ing);
            long per = Math.max(1, pick.amount);
            // инструмент на весь заказ один: топором обтёсывают все брёвна
            boolean stays = kept(node, option, take, pick);
            if (stays) kept.merge(pick.key(), per, Long::sum);
            totals.computeIfAbsent(pick.key(), k -> new double[1])[0] += stays ? per : perMinute > 0 ? take.flow() * minutes : per * node.crafts;
            ings.putIfAbsent(pick.key(), ing);
            picks.putIfAbsent(pick.key(), pick);
        }
        List<Node> old = new ArrayList<>(node.children);
        node.children.clear();
        try {
            for (Map.Entry<Object, double[]> e : totals.entrySet()) {
                Node child = null;
                for (Node o : old) {
                    if (o.stack.key().equals(e.getKey())) {
                        child = o;
                        break;
                    }
                }
                if (child == null) child = new Node(picks.get(e.getKey()).withAmount(1), node);
                child.ing = ings.get(e.getKey());
                child.needed = Math.max(1, (long) Math.ceil(e.getValue()[0] - 1e-6));
                node.children.add(child);
                // сам себя ресурс не заменит: слиток из пыли, пыль из слитка, который уже лежит в рюкзаке
                visit(child, !node.hasAncestor(e.getKey()));
                // не потраченное ждёт следующую ветку: один молот на всё дерево
                Long stays = kept.get(e.getKey());
                if (stays != null) surplus.merge(e.getKey(), stays, Long::sum);
            }
        } catch (Pending pending) {
            // обход прерван: возвращаем узлы, до которых не дошли, иначе пропадёт выбор рецептов в них
            for (Node o : old) if (!node.children.contains(o)) node.children.add(o);
            throw pending;
        }
    }

    /** Выбор игрока для этого ресурса, если он есть среди рецептов узла, иначе обычные правила. */
    private int initialChoice(Node node) {
        Pick pick = picks.get(node.stack.id().toString());
        if (pick != null) {
            if (pick.raw()) return -1;
            for (int i = 0; i < node.options.size(); i++) if (pick.matches(node.options.get(i).recipe)) return i;
        }
        return shortestFor(node) ? shortestChoice(node) : defaultChoice(node);
    }

    /**
     * Маршрут дерева. {@code everyNode}: записать выбор каждого узла, а не только сделанный игроком;
     * так калькулятор темпа повторит дерево, даже если сам выбрал бы иначе (он не учитывает инвентарь).
     */
    public Route route(boolean everyNode) {
        Route r = new Route();
        r.shortest = shortest;
        if (everyNode) collectPicks(root, r.picks);
        r.picks.putAll(picks);
        return r;
    }

    private static void collectPicks(Node node, Map<String, Pick> out) {
        if (node.options != null && node.choice >= -1) {
            Option o = node.chosen();
            out.put(node.stack.id().toString(), o == null ? Pick.RAW : Pick.of(o.recipe));
        }
        for (Node c : node.children) collectPicks(c, out);
    }

    /** Применяет маршрут: выбор пересчитается при следующем {@link #recompute()}. */
    public void apply(Route route) {
        if (route == null) return;
        picks.putAll(route.picks);
        shortest = route.shortest;
        root.choice = -2;
        root.children.clear();
        // дерево могло быть уже готово с выбором по умолчанию: пересчитать в ближайшем кадре
        ready = false;
    }

    /** Выбрать в узле этот рецепт, как будто игрок долистал до него стрелками. */
    public void choose(Node node, RecipeView recipe) {
        if (node.options == null) return;
        Pick pick = Pick.of(recipe);
        for (int i = 0; i < node.options.size(); i++) {
            if (!pick.matches(node.options.get(i).recipe)) continue;
            node.choice = i;
            picks.put(node.stack.id().toString(), Pick.of(node.options.get(i).recipe));
            node.children.clear();
            resetSameResource(node);
            recompute();
            return;
        }
    }

    /** Глубина ближайшего раскрытого игроком узла над этим (или его самого), 0, если такого нет. */
    private int expandedBase(Node node) {
        if (expanded.isEmpty()) return 0;
        for (Node n = node; n != null; n = n.parent) if (expanded.contains(n)) return n.depth;
        return 0;
    }

    /** Ближайший раскрытый игроком узел над этим (или он сам), null, если такого нет. */
    @org.jetbrains.annotations.Nullable
    private Node expandedOwner(Node node) {
        if (expanded.isEmpty()) return null;
        for (Node n = node; n != null; n = n.parent) if (expanded.contains(n)) return n;
        return null;
    }

    /** Раскрыть обрезанную ветку: под узлом снова доступна полная глубина и своя порция узлов. */
    public void expand(Node node) {
        if (!node.truncated) return;
        expanded.add(node);
        recompute();
    }

    /** Сколько вариантов ингредиента просматривать в поиске того, который можно получить. */
    private static final int PICK_LIMIT = 8;

    /**
     * Из взаимозаменяемых вариантов берём тот, что уже есть у игрока, потом тот, что добывается в мире, потом первый,
     * который вообще можно получить: сборки сводят одинаковые пластины к одной, и у остальных рецептов не остаётся.
     * Породы дерева между собой равны, из них берётся порода игрока, а без неё дуб, см. {@link #wood}.
     */
    private Stack pick(@org.jetbrains.annotations.Nullable Node node, Ing ing) {
        return pick(node, ing, Set.of());
    }

    /** @param path ресурсы, ради которых всё и делается: запас самого искомого предмета путём к нему не служит */
    private Stack pick(@org.jetbrains.annotations.Nullable Node node, Ing ing, Set<Object> path) {
        for (Stack o : ing.options) {
            if (pool.getOrDefault(o.key(), 0L) > 0 && !isAncestor(node, o) && !path.contains(o.key())) return o;
        }
        Stack first = ing.options.get(0);
        if (ing.options.size() == 1) return first;
        for (Stack o : ing.options) if (world.nature(o) != null && !isAncestor(node, o) && !path.contains(o.key())) return wood(node, ing, path, o);
        for (int i = 0; i < Math.min(PICK_LIMIT, ing.options.size()); i++) {
            Stack o = ing.options.get(i);
            if (!isAncestor(node, o) && !path.contains(o.key()) && obtainable(o)) return wood(node, ing, path, o);
        }
        return first;
    }

    /** Предметы, которые бывают из любой породы; первые два дают породу, которая есть у игрока. */
    private static final List<net.minecraft.tags.TagKey<Item>> WOODS = java.util.stream.Stream.of("logs", "planks", "wooden_slabs", "wooden_stairs",
            "wooden_fences", "fence_gates", "wooden_doors", "wooden_trapdoors", "wooden_pressure_plates", "wooden_buttons", "saplings", "leaves")
        .map(t -> net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.withDefaultNamespace(t))).toList();
    private static final String STRIPPED = "stripped_";

    /** Брёвна и доски из запаса; список собран по этому {@link #pool}, сколько их осталось, смотрим в нём. */
    private final List<Item> timber = new ArrayList<>();
    private Map<Object, Long> timberOf;

    /**
     * Рецепту годится любая порода, и первой в теге стоит случайная (акация). Своя порода лучше: бревно акации в рюкзаке
     * это уже половина досок. Нет никакой, берётся дуб. Не из дерева или дуба среди вариантов нет: остаётся {@code found}.
     */
    private Stack wood(@org.jetbrains.annotations.Nullable Node node, Ing ing, Set<Object> path, Stack found) {
        net.minecraft.tags.TagKey<Item> kind = woodKind(found);
        if (kind == null) return found;
        boolean natural = world.nature(found) != null;
        Stack own = null, oak = null, strippedOak = null;
        for (Stack o : ing.options) {
            if (o.item().isEmpty() || !o.item().is(kind) || isAncestor(node, o) || path.contains(o.key())) continue;
            String name = o.id().getPath();
            boolean vanilla = o.namespace().equals("minecraft"), isOak = vanilla && name.startsWith("oak_"),
                isStripped = vanilla && name.startsWith(STRIPPED + "oak_");
            boolean mine = (own == null || isOak || isStripped) && ownsWood(o, kind);
            if (!mine && !(isOak && oak == null) && !(isStripped && strippedOak == null)) continue;
            if (!mine && natural ? world.nature(o) == null : !obtainable(o)) continue;
            // и дуб, и другая порода на руках: дуб
            if (mine && (isOak || isStripped)) return o;
            if (mine) own = o;
            else if (isOak) oak = o;
            else strippedOak = o;
        }
        return own != null ? own : oak != null ? oak : strippedOak != null ? strippedOak : found;
    }

    @org.jetbrains.annotations.Nullable
    private static net.minecraft.tags.TagKey<Item> woodKind(Stack stack) {
        if (stack.item().isEmpty()) return null;
        for (net.minecraft.tags.TagKey<Item> t : WOODS) if (stack.item().is(t)) return t;
        return null;
    }

    /** Лежит ли у игрока бревно этой породы, а для изделия из досок и сами доски. */
    private boolean ownsWood(Stack option, net.minecraft.tags.TagKey<Item> kind) {
        if (timberOf != pool) {
            timberOf = pool;
            timber.clear();
            for (Object key : pool.keySet()) {
                if (key instanceof Item item && (item.builtInRegistryHolder().is(WOODS.get(0)) || item.builtInRegistryHolder().is(WOODS.get(1)))) timber.add(item);
            }
        }
        if (timber.isEmpty() || kind == WOODS.get(10) || kind == WOODS.get(11)) return false;
        boolean raw = kind == WOODS.get(0) || kind == WOODS.get(1);
        String wood = species(option.id());
        for (Item item : timber) {
            if (pool.getOrDefault(item, 0L) <= 0 || raw && !item.builtInRegistryHolder().is(WOODS.get(0))) continue;
            if (species(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)).equals(wood)) return true;
        }
        return false;
    }

    private static final java.util.regex.Pattern WOOD_SHAPE = java.util.regex.Pattern.compile(
        "_(log|wood|stem|hyphae|block|planks|slab|stairs|fence|fence_gate|door|trapdoor|pressure_plate|button)$");

    /** Порода по id вместе с модом: {@code minecraft:stripped_acacia_log} и {@code minecraft:acacia_planks} это {@code minecraft:acacia}. */
    private static String species(net.minecraft.resources.ResourceLocation id) {
        String name = id.getPath();
        if (name.startsWith(STRIPPED)) name = name.substring(STRIPPED.length());
        return id.getNamespace() + ":" + WOOD_SHAPE.matcher(name).replaceFirst("");
    }

    private static boolean isAncestor(@org.jetbrains.annotations.Nullable Node node, Stack stack) {
        return node != null && node.hasAncestor(stack.key());
    }

    /** Глубина и число просмотренных ресурсов в поиске пути, который не возвращается к узлу. */
    private static final int REACH_DEPTH = 3, REACH_BUDGET = 20;

    /** Чем кончаются пути к ресурсу: добычей, ничем (слиток из блока, блок из слитка) или самим узлом. */
    private enum Reach {OPEN, UNKNOWN, CIRCLE}

    /**
     * Есть ли к ресурсу путь в обход самого узла и всех, кто над ним. Стальную пыль дробят из стального слитка: для
     * слитка это не способ, даже если в рецепте дробилки названы слитки пяти модов, из которых делается один.
     */
    private Reach reach(Node node, Stack stack, Set<Object> path, int[] budget) {
        if (pool.getOrDefault(stack.key(), 0L) > 0 || world.nature(stack) != null || isOre(stack)) return Reach.OPEN;
        Loaded info = loaded(stack);
        if (!info.sources().isEmpty() || path.size() >= REACH_DEPTH || --budget[0] < 0) return Reach.OPEN;
        Reach out = Reach.UNKNOWN;
        path.add(stack.key());
        try {
            for (Candidate c : info.candidates()) {
                if (c.transfer() || c.recycling()) continue;
                Reach worst = Reach.OPEN;
                for (Ing ing : c.inputs()) {
                    if (ing.isEmpty() || worst == Reach.CIRCLE) continue;
                    Reach r = reach(node, ing, path, budget);
                    if (r.compareTo(worst) > 0) worst = r;
                }
                if (worst == Reach.OPEN) return worst;
                if (worst == Reach.CIRCLE) out = worst;
            }
            return out;
        } finally {
            path.remove(stack.key());
        }
    }

    private Reach reach(Node node, Ing ing, Set<Object> path, int[] budget) {
        Reach out = null;
        for (int i = 0; i < Math.min(PICK_LIMIT, ing.options.size()); i++) {
            Stack o = ing.options.get(i);
            // сюда годится и сам искомый предмет: подмена его двойником из другого мода тоже круг
            if (o.key().equals(node.stack.key())) return Reach.CIRCLE;
            Reach r = null;
            if (node.hasAncestor(o.key())) r = Reach.CIRCLE;
            else if (path.contains(o.key())) r = Reach.UNKNOWN;
            else if (obtainable(o)) r = reach(node, o, path, budget);
            if (r == Reach.OPEN) return r;
            if (r != null && (out == null || r.compareTo(out) > 0)) out = r;
        }
        // ингредиент, о котором ничего не известно, это тупик, а не круг
        return out == null ? Reach.OPEN : out;
    }

    /** Известен ли хоть один путь к ресурсу, кроме перелива из тары. */
    private boolean obtainable(Stack stack) {
        if (world.nature(stack) != null || isOre(stack)) return true;
        Loaded info = loaded(stack);
        if (!info.sources().isEmpty()) return true;
        for (Candidate c : info.candidates()) if (!c.transfer()) return true;
        return false;
    }

    /** Предмет, которого в выживании нет: командный блок, яйцо призыва, неломаемый блок без рецепта и дропа. */
    private boolean creative(Stack stack) {
        net.minecraft.world.item.Item item = stack.item().getItem();
        boolean suspect = item instanceof net.minecraft.world.item.GameMasterBlockItem || item instanceof net.minecraft.world.item.SpawnEggItem
            || item instanceof net.minecraft.world.item.BlockItem b && b.getBlock().defaultDestroyTime() < 0;
        return suspect && !obtainable(stack);
    }

    /** Вход остаётся после работы: пресс-форма, катализатор, инструмент, предмет, который верстак возвращает целым. */
    boolean kept(Node node, Option option, Takes.Take take, Stack input) {
        return take.kept() || isTool(node, option, input)
            || !input.item().isEmpty() && !option.recycling && isGrid(option.category) && world.remainder(input).is(input.item().getItem());
    }

    /** Инструмент работает, а не расходуется: остаётся в сетке или это топор, кирка, лопата, мотыга, ножницы. */
    private boolean isTool(Node node, Option option, Stack input) {
        net.minecraft.world.item.ItemStack item = input.item();
        if (item.isEmpty() || !item.isDamageableItem() || option.recycling || isEquipment(node.stack)) return false;
        return item.getItem() instanceof net.minecraft.world.item.DiggerItem || item.getItem() instanceof net.minecraft.world.item.ShearsItem
            || world.remainder(input).is(item.getItem());
    }

    private void loadOptions(Node node) {
        Loaded info = loaded(node.stack);
        Object self = node.stack.key();
        boolean small = small(node.stack);
        List<Option> out = new ArrayList<>();
        for (Candidate c : info.candidates()) {
            if (out.size() >= 64) break;
            boolean cyclic = false, pair = false;
            for (Ing ing : c.inputs()) {
                if (ing.isEmpty()) continue;
                boolean allAncestors = true, allReverse = true;
                for (Stack o : ing.options) {
                    if (!node.hasAncestor(o.key())) allAncestors = false;
                    if (!info.madeFromThis().contains(o.key())) allReverse = false;
                    // починка и улучшение берут на вход сам предмет: получить его так нельзя
                    // (на сборке RepYS «починка духами» из Malum выбиралась как рецепт лука)
                    if (o.key().equals(self)) cyclic = true;
                }
                if (allAncestors) cyclic = true;
                // обратимая пара это «слиток из блока, блок из слитков»: у обоих рецептов один вид входа.
                // Рецепт из нескольких видов (лук из палок и нити) обратимым не считается, даже если мод умеет
                // разбирать лук обратно на палки и нить: иначе в больших сборках дерево уходит в экзотику.
                if (allReverse && c.singleKind()) pair = true;
            }
            if (cyclic) continue;
            // вход добывается в мире: круга нет (камень из булыжника, хотя камень дробят обратно в булыжник)
            if (c.fromNature() && !packing(c, node.stack)) pair = false;
            // блок складывают из слитков, хотя он на них и разбирается: другого обычного пути у него нет
            if (isStorage(node.stack) && joins(c, self)) pair = false;
            boolean packed = packing(c, node.stack);
            boolean reversible = pair || c.unpacking() || packed;
            boolean share = small && reversible && isShare(c, node.stack);
            out.add(new Option(c, reversible && !share, share, pair && splits(c, self), packed));
        }
        node.options = out;
        List<String> nature = world.nature(node.stack);
        // блок руды ставит генерация: моб, который изредка роняет его, тут ни при чём
        boolean ore = nature == null && isOre(node.stack);
        node.sources = nature != null ? String.join(", ", nature) : ore ? "" : info.sources();
        if (node.sources.isEmpty() && nature == null && !ore) node.sources = byproductOf(out);
    }

    /** «попутно: Жаровой контур», если ресурс получается только вторым выходом, иначе пусто. */
    private static String byproductOf(List<Option> options) {
        Set<String> machines = new LinkedHashSet<>();
        for (Option o : options) {
            if (o.usual()) return "";
            if (o.side && !o.transfer && !o.recycling) machines.add(o.category.title.getString());
        }
        if (machines.isEmpty()) return "";
        String names = String.join(", ", machines.stream().limit(2).toList());
        return net.minecraft.network.chat.Component.translatable("rysindex.tree.byproduct", names).getString();
    }

    /** Целое из мелких долей (слиток из девяти самородков): это не добыча, даже если обратного рецепта в сборке нет. */
    private static boolean packing(Candidate c, Stack result) {
        if (!c.singleKind() || small(result)) return false;
        for (Ing ing : c.inputs()) if (!ing.isEmpty() && !small(ing.options.get(0))) return false;
        return true;
    }

    /**
     * Мелкая доля металла по тегам: у неё обычный путь это целое. По одним рецептам самородок из слитка не отличить
     * от слитка из блока, обе пары 9 к 1.
     */
    private static boolean small(Stack stack) {
        for (String tag : stack.tags()) {
            if (tag.equals("c:nuggets") || tag.equals("c:tiny_dusts") || tag.equals("c:small_dusts")) return true;
        }
        return false;
    }

    private static boolean isStorage(Stack stack) {
        for (String tag : stack.tags()) if (tag.equals("c:storage_blocks")) return true;
        return false;
    }

    /** Рецепт складывает: один вид входа, и потрачено больше, чем вышло. */
    private static boolean joins(Candidate c, Object key) {
        return c.singleKind() && joins(c.inputs(), c.recipe(), key);
    }

    private static boolean joins(List<Ing> inputs, RecipeView recipe, Object key) {
        long in = 0;
        for (Ing ing : inputs) if (!ing.isEmpty()) in += Math.max(1, ing.options.get(0).amount);
        return in > perCraft(recipe, key);
    }

    /** Рецепт дробит: один вид входа, и на выходе ресурса больше, чем потрачено. */
    private static boolean splits(Candidate c, Object key) {
        if (!c.singleKind()) return false;
        long in = 0;
        for (Ing ing : c.inputs()) if (!ing.isEmpty()) in += Math.max(1, ing.options.get(0).amount);
        return perCraft(c.recipe(), key) > in;
    }

    /** Мелкая доля из целого, которое само получается не из этой же доли: самородок из слитка. */
    private boolean isShare(Candidate c, Stack part) {
        if (c.recycling() || !splits(c, part.key())) return false;
        for (Ing ing : c.inputs()) {
            for (Stack whole : ing.options) if (hasOwnWay(whole, part.key())) return true;
        }
        return false;
    }

    /** Есть ли у целого путь кроме сборки из этой доли, разборки большего и переработки изделий. */
    private boolean hasOwnWay(Stack whole, Object part) {
        Loaded info = loaded(whole);
        if (!info.sources().isEmpty()) return true;
        for (Candidate c : info.candidates()) {
            if (c.unpacking() || c.recycling() || c.transfer()) continue;
            boolean own = true;
            for (Ing ing : c.inputs()) {
                if (ing.isEmpty()) continue;
                boolean circular = true, allReverse = true;
                for (Stack o : ing.options) {
                    if (!o.key().equals(part) && !o.key().equals(whole.key())) circular = false;
                    if (!info.madeFromThis().contains(o.key())) allReverse = false;
                }
                if (circular || (allReverse && c.singleKind())) own = false;
            }
            if (own) return true;
        }
        return false;
    }

    /** Сколько ресурса даёт одно выполнение рецепта. */
    private static long perCraft(RecipeView recipe, Object key) {
        for (Stack out : recipe.outputs()) if (out.key().equals(key)) return Math.max(1, out.amount);
        return 1;
    }

    /** Инструмент, оружие, броня: предмет с прочностью; конская броня прочности не имеет, но плавится так же. */
    private static boolean isEquipment(Stack stack) {
        net.minecraft.world.item.ItemStack item = stack.item();
        if (item.isEmpty()) return false;
        if (item.isDamageableItem() || item.getItem() instanceof net.minecraft.world.item.AnimalArmorItem) return true;
        // ранец с запасом энергии вместо прочности
        for (String tag : stack.tags()) if (tag.equals("c:armors") || tag.equals("c:tools")) return true;
        return false;
    }

    private static final Set<String> MATERIAL_TAGS = Set.of("c:ingots", "c:nuggets", "c:dusts", "c:tiny_dusts", "c:small_dusts",
        "c:gems", "c:raw_materials", "c:plates", "c:rods", "c:gears", "c:wires", "c:storage_blocks", "c:ores");

    /** Изделие, а не материал: у пыли, пластин и слитков есть общие теги, у двери или поршня их нет. */
    private static boolean isProduct(Stack stack) {
        if (stack.item().isEmpty()) return false;
        if (isEquipment(stack)) return true;
        for (String tag : stack.tags()) if (MATERIAL_TAGS.contains(tag)) return false;
        return true;
    }

    /**
     * Рецепт уничтожает изделие ради сырья. Либо на вход идут одни инструменты и броня (плавка кирки в самородок),
     * либо машина берёт среди прочего снаряжение, сделанное из этого же ресурса (кирка с песком в слитки), либо
     * единственный вход это изделие из этого же ресурса (дверь в слитки). Инструмент, которым работают на верстаке
     * (молот и слиток в пластину), сюда не попадает: он остаётся у игрока.
     */
    private static boolean isRecycling(Stack result, List<Ing> inputs, boolean singleKind, boolean machine, Set<Object> usedIn) {
        if (isEquipment(result)) return false;
        boolean onlyEquipment = true;
        for (Ing ing : inputs) {
            if (ing.isEmpty()) continue;
            boolean anyEquipment = false, allEquipment = true, allProducts = true, allUsed = true;
            for (Stack o : ing.options) {
                boolean equipment = isEquipment(o);
                anyEquipment |= equipment;
                allEquipment &= equipment;
                allUsed &= usedIn.contains(o.key());
                if (allUsed) allProducts &= isProduct(o);
            }
            if (!anyEquipment) onlyEquipment = false;
            if (allUsed && (machine && allEquipment || singleKind && allProducts)) return true;
        }
        return onlyEquipment;
    }

    private static final Set<String> MINERAL_TAGS = Set.of("c:ingots", "c:nuggets", "c:gems", "c:raw_materials", "c:dusts",
        "c:tiny_dusts", "c:small_dusts");

    private static boolean isMineral(Stack stack) {
        for (String tag : stack.tags()) if (MINERAL_TAGS.contains(tag)) return true;
        return false;
    }

    /** Вход это хранилище материала: блок слитков, тюк, мешок. По одному рецепту его не отличить от бревна, решает общий тег. */
    private static boolean isStorage(List<Ing> inputs) {
        for (Ing ing : inputs) {
            for (Stack o : ing.options) for (String tag : o.tags()) if (tag.startsWith("c:storage_blocks")) return true;
        }
        return false;
    }

    /** Что игрок вообще не ищет у мобов и в сундуках: металл выплавляют. */
    private static final Set<String> METAL_TAGS = Set.of("c:ingots", "c:nuggets", "c:plates", "c:storage_blocks");

    private static boolean isMetal(Stack stack) {
        for (String tag : stack.tags()) if (METAL_TAGS.contains(tag)) return true;
        return false;
    }

    /**
     * Перелив: предмет с жидкостью отдаёт её (ведро, цистерна, упаковка) или пустая тара наполняется. Решает содержимое
     * предмета, а не его название, поэтому творческий бак сюда попадает вместе с ведром. Мёд из бутылки узнаётся по
     * оставшейся бутылке: бака у неё нет.
     */
    private static boolean isTransfer(World world, Stack result, RecipeView recipe, List<Ing> inputs) {
        List<Stack> liquidsOut = recipe.outputs().stream().filter(o -> o.item().isEmpty()).toList();
        Stack onlyInput = null;
        int items = 0;
        List<Stack> liquidsIn = new ArrayList<>();
        for (Ing ing : inputs) {
            if (ing.isEmpty()) continue;
            Stack first = ing.options.get(0);
            if (first.item().isEmpty()) {
                liquidsIn.add(first);
                continue;
            }
            items++;
            onlyInput = first;
            for (Stack out : liquidsOut) {
                for (int i = 0; i < Math.min(4, ing.options.size()); i++) if (world.holds(ing.options.get(i), out)) return true;
            }
        }
        if (items == 1 && liquidsIn.isEmpty() && !liquidsOut.isEmpty()) {
            net.minecraft.world.item.ItemStack left = world.remainder(onlyInput);
            for (Stack out : recipe.outputs()) if (!left.isEmpty() && out.item().is(left.getItem())) return true;
        }
        if (items > 1 || result.item().isEmpty()) return false;
        for (Stack in : liquidsIn) if (world.holds(result, in)) return true;
        return items == 1 && !liquidsIn.isEmpty() && world.remainder(result).is(onlyInput.item().getItem());
    }

    /** То же для карточки: у жидкости слив из ведра и ячейки стоит после настоящих рецептов ({@link Lookup#find}). */
    static boolean pours(Stack result, RecipeView recipe) {
        return pours(World.GAME, result, recipe);
    }

    static boolean pours(World world, Stack result, RecipeView recipe) {
        try {
            return result.item().isEmpty() && recipe.isCrafting() && isTransfer(world, result, recipe, recipe.inputs());
        } catch (RuntimeException | LinkageError e) {
            // рецепт не прочитался: стоит, где стоял
            return false;
        }
    }

    /**
     * Попутный выход. Машина с темпом сама говорит, какой выход у неё главный. У остальных главный первый; жидкости
     * одной перегонки равны между собой.
     */
    private static boolean isSide(Object key, RecipeView recipe, Takes takes) {
        List<Stack> outs = recipe.outputs();
        var rate = takes.rate;
        Object main = rate != null && rate.main() < rate.outs().size() ? Takes.key(rate.outs().get(rate.main())) : null;
        if (main != null) {
            for (Stack o : outs) if (o.key().equals(main)) return !main.equals(key);
        }
        if (outs.isEmpty() || outs.get(0).key().equals(key)) return false;
        boolean liquid = false;
        for (Stack o : outs) if (o.key().equals(key)) liquid = o.item().isEmpty();
        return !liquid || !outs.get(0).item().isEmpty();
    }

    /** Есть ли среди вариантов каждого ингредиента тот, что добывается в мире. */
    private boolean isFromNature(List<Ing> inputs) {
        for (Ing ing : inputs) {
            if (ing.isEmpty()) continue;
            boolean any = false;
            for (int i = 0; i < Math.min(16, ing.options.size()) && !any; i++) any = world.nature(ing.options.get(i)) != null;
            if (!any) return false;
        }
        return true;
    }

    private static final Set<String> MELTABLE_TAGS = Set.of("c:ingots", "c:raw_materials", "c:ores", "c:dusts", "c:gems");

    /** Расплав или металл из одного предмета, который сам не материал: компас, дверь, самородок, блок. */
    private boolean isWasteful(Stack result, Category category, List<Ing> inputs) {
        if (!result.item().isEmpty() && !isMetal(result) || isGrid(category)) return false;
        Stack only = null;
        for (Ing ing : inputs) {
            if (ing.isEmpty() || ing.options.get(0).item().isEmpty()) continue;
            if (only != null) return false;
            only = ing.options.get(0);
        }
        if (only == null || world.nature(only) != null) return false;
        for (String tag : only.tags()) if (MELTABLE_TAGS.contains(tag)) return false;
        return true;
    }

    private static boolean isGrid(Category category) {
        if (category.id.getPath().contains("crafting")) return true;
        for (Stack s : category.stations) if (s.key() == net.minecraft.world.item.Items.CRAFTING_TABLE) return true;
        return false;
    }

    /** Сколько разных видов ресурсов на входе рецепта: девять слитков в сетке это один вид. */
    private static int distinctKinds(List<Ing> inputs) {
        Set<Object> kinds = new HashSet<>();
        for (Ing ing : inputs) if (!ing.isEmpty() && !ing.options.isEmpty()) kinds.add(ing.options.get(0).key());
        return kinds.size();
    }

    /**
     * Рецепты ресурса. Это самая долгая часть построения: поиск по всем рецептам сборки и разбор их входов.
     * Результат кэшируется на время жизни дерева и в общем кэше снимка; при построении по частям здесь же
     * проверяется бюджет времени.
     */
    private Loaded loaded(Stack stack) {
        Object key = stack.key();
        Loaded cached = loaded.get(key);
        if (cached != null) return cached;
        boolean game = world == World.GAME;
        cached = game ? Shared.get(stack) : null;
        if (cached != null) {
            loaded.put(key, cached);
            return cached;
        }
        if (deadline != 0 && searched && System.nanoTime() > deadline) throw Pending.INSTANCE;
        searched = true;
        boolean complete = false;
        Set<Object> madeFromThis = new HashSet<>();
        // изделия, на которые ресурс идёт вместе с другими, по рецептам их же мода: их разборка это переработка
        Set<Object> usedIn = new HashSet<>();
        List<Candidate> candidates = new ArrayList<>();
        Origins origins = new Origins();
        // снимок может смениться посреди расчёта (его публикует поток индексации): в общий кеш результат
        // кладётся, только если снимок и источник остались теми, по которым он собран
        Snapshot snapAt = Indexer.snapshot();
        Foreign.Source srcAt = Foreign.get();
        boolean mineral = isMineral(stack);
        try {
            // что делается из этого предмета
            for (Snapshot.Entry e : game ? snapAt.consuming(stack) : world.consuming(stack)) {
                boolean single = distinctKinds(e.recipe().inputs()) == 1;
                String ns = e.recipe().id() == null ? null : e.recipe().id().getNamespace();
                for (Stack o : e.recipe().outputs()) {
                    if (single) madeFromThis.add(o.key());
                    if (!single && o.namespace().equals(ns) || isEquipment(o)) usedIn.add(o.key());
                }
            }
            for (Lookup.Group g : world.producing(stack)) {
                for (RecipeView r : g.recipes()) {
                    if (!r.isCrafting()) {
                        // дроп и лут не выполняются игроком как рецепт: это подсказка, где добыть
                        if (r instanceof works.repka.rysindex.content.SourceView sv) origins.add(g.category().id, sv);
                        continue;
                    }
                    if (candidates.size() >= 96) continue;
                    Takes takes = Takes.of(r, r.inputs());
                    List<Ing> inputs = takes.inputs();
                    int kinds = 0;
                    for (Ing ing : inputs) if (!ing.isEmpty()) kinds++;
                    // без входов: генератор из ничего или непрочитанная раскладка. Машина семьи, которой хватает вращения
                    // или энергии, это настоящий рецепт (окалина у Маховика, 0.3.35)
                    if (kinds == 0 && !takes.poweredOnly(r, key)) continue;
                    boolean singleKind = distinctKinds(inputs) == 1;
                    // «разборка» (хранилище даёт четыре и больше штук, как блок в слитки) не путь добычи. Бревно в доски и
                    // доски в палки сюда не входят: это обычное изготовление. Металл и самоцветы горстью из одного предмета
                    // это разборка всегда, даже если мод не отметил свой блок общим тегом
                    boolean unpacking = false;
                    if (kinds == 1 && r.ticks() == 0 && (mineral || isStorage(inputs))) {
                        for (Stack o : r.outputs()) {
                            if (o.key().equals(key) && o.amount >= 4) unpacking = true;
                        }
                    }
                    boolean fromNature = kinds > 0 && isFromNature(inputs);
                    candidates.add(new Candidate(g.category(), r, takes, inputs, unpacking, singleKind,
                        kinds > 0 && isRecycling(stack, inputs, singleKind, r.ticks() > 0, usedIn), isTransfer(world, stack, r, inputs), isSide(key, r, takes),
                        fromNature, fromNature && kinds == 1 && !isGrid(g.category()), isWasteful(stack, g.category(), inputs)));
                    // входы и выходы уже прочитаны; раскладка JEI нужна только для показа, а держать её
                    // у каждого кандидата каждого дерева дорого по памяти
                    r.release();
                }
            }
            // перелив из тары не способ получить ресурс: он в конце списка, как и в карточке
            candidates.sort(java.util.Comparator.comparing(Candidate::transfer));
            complete = true;
        } catch (Throwable ignored) {
            // без рецептов узел считается сырьём
        }
        Loaded result = new Loaded(candidates, madeFromThis, origins.text(), origins.fromMobs());
        loaded.put(key, result);
        if (complete && game) Shared.put(stack, result, snapAt, srcAt);
        return result;
    }

    /**
     * Рецепты ресурсов, общие для всех деревьев: доски целей, дерева, калькулятора темпа, сравнения маршрутов. Без него
     * каждое дерево заново ищет рецепты и строит раскладки JEI тех же узлов (около 6 мс на узел в большой сборке).
     * Живёт, пока не сменились снимок индекса и источник рецептов. Ключ это ресурс целиком, с подтипом:
     * дерево книги с одними чарами не берёт рецепты книги с другими.
     */
    /** Забыть общий кеш рецептов: он держит рецепты JEI и снимок, а сам чистится только при следующем дереве. */
    public static void clearShared() {
        Shared.clear();
    }

    private static final class Shared {
        private static final int LIMIT = 4096;
        private static final Map<Stack, Loaded> MAP = new HashMap<>();
        private static Snapshot snapshot;
        private static Foreign.Source source;

        static synchronized Loaded get(Stack stack) {
            check();
            return MAP.get(stack);
        }

        static synchronized void put(Stack stack, Loaded value, Snapshot snapAt, Foreign.Source srcAt) {
            check();
            // собран по прежнему снимку: остаётся только в дереве, которое Board перестроит после переиндексации
            if (snapAt != snapshot || srcAt != source) return;
            if (MAP.size() >= LIMIT) MAP.clear();
            MAP.put(stack.withAmount(1), value);
        }

        static synchronized void clear() {
            MAP.clear();
            snapshot = null;
            source = null;
        }

        private static void check() {
            Snapshot snap = Indexer.snapshot();
            Foreign.Source foreign = Foreign.get();
            if (snap != snapshot || foreign != source) {
                MAP.clear();
                snapshot = snap;
                source = foreign;
            }
        }
    }

    // --- выбор по умолчанию ---

    /** Чего стоит станция: есть, ванильная (печь из восьми булыжников), неизвестно, нет, машину надо построить (и ступени). */
    private static final int BASIC = 1, UNKNOWN = 4, MISSING = 6, BUILD = 6, STAGE = 2;
    /** Чужой рецепт при своём; прямая переработка добытого в мире; ингредиент, о котором неизвестно, откуда он. */
    private static final int FOREIGN = 3, PROCESSING = -2, UNSEEN = 5;
    /** Расплавленное изделие вместо слитка; ингредиент, который сам делается из этого же ресурса. */
    private static final int WASTEFUL = 2, PACKED = 12, CIRCULAR = 50;
    /** Всё нужное уже лежит у игрока, не хватает только станции: это ближе, чем свой рецепт с длинной подготовкой. */
    private static final int IN_HAND = -FOREIGN - 1;
    /** Форма, которой у игрока нет и которую ещё делать: это отдельная работа, чужой рецепт без формы ближе. */
    private static final int MOLD = FOREIGN + 1;
    /** Столько лучших способов проверяется на неизвестные ингредиенты: их рецепты приходится искать. */
    private static final int UNSEEN_LIMIT = 12;
    private static final int NEVER = 1000;

    /** Способ узла с его ценой: меньше лучше, при равной цене раньше по порядку категорий. */
    private static final class Rated {
        final int index, access;
        final Option option;
        int cost;
        boolean checked;

        Rated(int index, Option option, int access, int cost) {
            this.index = index;
            this.option = option;
            this.access = access;
            this.cost = cost;
        }
    }

    /** Рецепт написала сама сборка: это путь, который она задумала. */
    private static boolean isPack(RecipeView recipe) {
        return recipe.id() != null && recipe.id().getNamespace().equals("kubejs");
    }

    private int access(Category category, RecipeView recipe) {
        Machines.Need need = world.need(category, recipe);
        if (need != null) return BUILD + STAGE * need.stage();
        return switch (world.station(category)) {
            case OWNED -> 0;
            case UNKNOWN -> UNKNOWN;
            case MISSING -> isBasic(category) ? BASIC : MISSING;
        };
    }

    /** Станция игры: печь, плавильня, камнерез. Её отсутствие в рюкзаке ничего не значит, она делается за минуту. */
    private static boolean isBasic(Category category) {
        for (Stack s : category.stations) if (!s.item().isEmpty()) return s.namespace().equals("minecraft");
        return false;
    }

    /**
     * Какой рецепт взять по умолчанию. По порядку:
     * <ol>
     *   <li>рецепт, который задал игрок или сборка;</li>
     *   <li>то, что добывается в мире ({@link World#nature}: порода, руда, бревно и то, что из них выпадает), это сырьё,
     *       даже если у него есть свой рецепт. Самородок из слитка остаётся: доля от целого обычнее добычи;</li>
     *   <li>рецепт, для которого у игрока есть все ингредиенты и станция ему доступна. Если нет только станции, рецепт
     *       становится дешевле, см. {@link #IN_HAND};</li>
     *   <li>разборка обратимой пары (блок в слитки), если целое лежит у игрока и его хватает на всё нужное;</li>
     *   <li>если своего рецепта нет, а предмет добывается с мобов, из блоков или сундуков, он считается сырьём: в больших
     *       сборках у нити или кости десятки рецептов из чужих модов, и дерево уходило в них вместо «убить паука».
     *       Металл сюда не входит: слиток с зомби это случайность, а не путь. Свой рецепт, который лишь складывает
     *       другую добычу в эту (четыре кроличьи шкурки в кожу), тоже уступает мобу, см. {@link #packsLoot};</li>
     *   <li>самый дешёвый способ: станция, которая есть, раньше неизвестной и той, которой нет, непостроенная машина
     *       последняя, и чем выше ступень, тем дальше. Свой рецепт (мод предмета) раньше чужого, плавка добытого раньше
     *       обоих. Рецепт самой сборки (kubejs) равен своему. Форма, которую ещё надо сделать, стоит дороже чужого
     *       рецепта без неё. Способ, в котором
     *       неизвестно, откуда ингредиент, уступает соседнему, а ходящий по кругу не берётся;</li>
     *   <li>переработка изделия в сырьё (переплавка кирки) и наполнение тары, только если другого пути нет.</li>
     * </ol>
     * Попутный выход и опорожнение тары сами не выбираются: такой ресурс остаётся сырьём с пометкой, откуда он.
     * Частичное наличие ингредиентов не учитывается: одна общая доска в рецепте ритуала перевешивала верстак.
     * Порядок вариантов в узле от станций не меняется: меняется только выбор по умолчанию.
     */
    private int defaultChoice(Node node) {
        // рецепт по умолчанию, который задал игрок или сборка, главнее любых догадок
        RecipeRef preferred = world.preferred(node.stack);
        if (preferred != null) {
            for (int i = 0; i < node.options.size(); i++) {
                if (preferred.matches(node.options.get(i).category, node.options.get(i).recipe)) return i;
            }
        }
        boolean top = isTop(node), anyOwn = false, anyShare = false;
        String namespace = node.stack.namespace();
        List<Rated> usual = new ArrayList<>();
        Rated hand = null, side = null, last = null, ready = null;
        for (int i = 0; i < node.options.size(); i++) {
            Option o = node.options.get(i);
            if (o.packed && !o.recycling) {
                usual.add(new Rated(i, o, access(o.category, o.recipe), access(o.category, o.recipe) + PACKED));
                continue;
            }
            if (o.reversible && (!o.split || o.recycling || o.transfer)) continue;
            boolean isOwn = o.share || (o.recipe.id() != null && o.recipe.id().getNamespace().equals(namespace));
            int access = access(o.category, o.recipe);
            Rated r = new Rated(i, o, access, access + (o.wasteful ? WASTEFUL : 0)
                + (o.processing ? PROCESSING : isOwn || isPack(o.recipe) ? 0 : FOREIGN));
            if (o.transfer) {
                // пустую тару наполняют, а жидкость из полной не добывают
                if (isFilling(o)) last = better(last, r, NEVER / 2);
            } else if (o.recycling) {
                last = better(last, r, 0);
            } else if (o.reversible) {
                if (covered(node, o)) hand = better(hand, r, 0);
            } else if (o.side) {
                side = better(side, r, 0);
            } else {
                usual.add(r);
                boolean inHand = access <= MISSING && allInHand(node, o);
                if (inHand && access > UNKNOWN) r.cost += IN_HAND;
                if (needsMold(o)) r.cost += MOLD;
                // своя машина, которую ещё строить, не повод бросать то, что выпадает само
                anyOwn |= isOwn && access <= MISSING;
                anyShare |= o.share;
                if (inHand && access <= UNKNOWN) ready = better(ready, r, 0);
            }
        }
        if (!top && !anyShare && world.nature(node.stack) != null) {
            if (hand == null) return -1;
            node.fromHand = true;
            return hand.index;
        }
        if (ready != null) return ready.index;
        // блок руды добывается, даже если жил генерации никто не прочитал: без этого он «делался» линзой шахтёра
        if (!top && isOre(node.stack)) return -1;
        if (hand != null && !anyOwn) {
            node.fromHand = true;
            return hand.index;
        }
        Rated best = cheapest(node, usual);
        if (!anyOwn && !top && drops(node) && !(best != null && best.access <= MISSING
            && (isMetal(node.stack) || best.option.fromNature && best.access <= BASIC))) return -1;
        if (best != null) return !top && packsLoot(node, best.option) ? -1 : best.index;
        if (side != null) return top ? side.index : -1;
        return last == null ? -1 : last.index;
    }

    /** Наполнение тары: на входе жидкость, на выходе предмет. */
    private static boolean isFilling(Option o) {
        for (Ing ing : o.takes.inputs()) if (ing.options.get(0).item().isEmpty()) return true;
        return false;
    }

    private static Rated better(@org.jetbrains.annotations.Nullable Rated old, Rated r, int extra) {
        r.cost += extra;
        return old == null || r.cost < old.cost ? r : old;
    }

    /** Узел выпадает с мобов, из блоков или лежит в сундуках. */
    private static boolean drops(Node node) {
        return node.sources != null && !node.sources.isEmpty();
    }

    /**
     * Предмет выпадает с мобов, а рецепт только складывает в него другую добычу, которой уходит больше, чем выходит: проще
     * убить корову, чем четырёх кроликов. Костная мука из кости сюда не входит (её выходит больше), рецепт самой сборки
     * тоже: такой путь она задумала. Есть нужное на руках, рецепт в силе.
     */
    private boolean packsLoot(Node node, Option o) {
        if (isPack(o.recipe) || !loaded(node.stack).fromMobs() || isMetal(node.stack) || isEquipment(node.stack)) return false;
        List<Ing> inputs = o.takes.inputs();
        if (distinctKinds(inputs) != 1 || !joins(inputs, o.recipe, node.stack.key())) return false;
        for (Ing ing : inputs) {
            if (ing.isEmpty()) continue;
            Stack pick = pick(node, ing);
            if (pool.getOrDefault(pick.key(), 0L) > 0 || !onlyLoot(pick)) return false;
        }
        return true;
    }

    /** Ресурс только выпадает: в мире его не добыть, своего рецепта и рецепта сборки у него нет. */
    private boolean onlyLoot(Stack stack) {
        if (world.nature(stack) != null || isOre(stack)) return false;
        Loaded info = loaded(stack);
        if (info.sources().isEmpty()) return false;
        for (Candidate c : info.candidates()) {
            if (c.transfer() || c.recycling() || c.side() || c.unpacking()) continue;
            if (isPack(c.recipe()) || c.recipe().id() != null && c.recipe().id().getNamespace().equals(stack.namespace())) return false;
        }
        return true;
    }

    /** Нужна ли рецепту форма, которой нет ни в запасе, ни в мире: её саму придётся делать. */
    private boolean needsMold(Option o) {
        for (Ing ing : o.takes.inputs()) {
            if (!ing.kept) continue;
            boolean near = false;
            for (Stack s : ing.options) {
                near |= pool.getOrDefault(s.key(), 0L) > 0 || world.nature(s) != null || !loaded(s).sources().isEmpty();
                if (near) break;
            }
            if (!near) return true;
        }
        return false;
    }

    private boolean allInHand(Node node, Option o) {
        boolean any = false;
        for (Ing ing : o.takes.inputs()) {
            any = true;
            boolean have = false;
            for (Stack s : ing.options) have |= pool.getOrDefault(s.key(), 0L) > 0 && !node.hasAncestor(s.key());
            if (!have) return false;
        }
        return any;
    }

    /** Самый дешёвый способ с поправкой на ингредиенты, о которых неизвестно, откуда они. */
    @org.jetbrains.annotations.Nullable
    private Rated cheapest(Node node, List<Rated> usual) {
        for (int checked = 0; ; checked++) {
            Rated best = null;
            for (Rated r : usual) if (r.cost < NEVER && (best == null || r.cost < best.cost)) best = r;
            if (best == null || best.checked || checked >= UNSEEN_LIMIT) return best;
            best.checked = true;
            for (Ing ing : best.option.takes.inputs()) {
                Stack pick = pick(node, ing);
                Reach reach = pool.getOrDefault(pick.key(), 0L) > 0 ? Reach.OPEN : !obtainable(pick) ? Reach.UNKNOWN
                    : reach(node, pick, new HashSet<>(), new int[] {REACH_BUDGET});
                if (reach == Reach.OPEN) continue;
                if (best.option.packed) {
                    best.cost += NEVER;
                    break;
                }
                // ресурс самой сборки без рецепта добывается её механикой: рецепт из него она и задумала
                if (reach == Reach.UNKNOWN && isPack(best.option.recipe) && pick.namespace().equals("kubejs")) continue;
                // сама цель хоть как-то раскрывается, остальным круг ни к чему
                best.cost += creative(pick) ? NEVER : reach == Reach.UNKNOWN ? UNSEEN : isTop(node) ? CIRCULAR : NEVER;
                break;
            }
        }
    }

    /** Хватает ли запаса игрока, чтобы закрыть узел этой разборкой целиком. */
    private boolean covered(Node node, Option o) {
        long per = perCraft(o.recipe, node.stack.key());
        long crafts = (node.remaining() + per - 1) / per;
        long need = 0;
        Object source = null;
        for (Ing ing : o.takes.inputs()) {
            Stack pick = pick(node, ing);
            if (source == null) source = pick.key();
            need += Math.max(1, pick.amount) * crafts;
        }
        return source != null && pool.getOrDefault(source, 0L) >= need;
    }

    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> ORES =
        net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.parse("c:ores"));

    /** Блок руды: добывается в мире, а не делается. */
    private static boolean isOre(Stack stack) {
        net.minecraft.world.item.ItemStack item = stack.item();
        return !item.isEmpty() && item.is(ORES);
    }

    // --- кратчайший путь ---

    /** Насколько глубоко и широко искать: без границ перебор всех рецептов большой сборки не закончится. */
    private static final int SHORT_DEPTH = 4;
    private static final int SHORT_OPTIONS = 12;
    private static final int SHORT_ITEMS = 1500;
    private static final int FAR = 1000;

    private boolean shortest;
    private final Map<Object, Integer> costMemo = new HashMap<>();
    private final Map<Object, RecipeView> bestMemo = new HashMap<>();

    public boolean shortest() {
        return shortest;
    }

    /**
     * Включает выбор рецептов по наименьшему числу шагов вместо обычных правил. Выбор во всех узлах
     * сбрасывается и считается заново; после этого игрок по-прежнему может менять рецепт в любом узле.
     */
    public void setShortest(boolean value) {
        shortest = value;
        picks.clear();
        root.choice = -2;
        root.children.clear();
        recompute();
    }

    private int shortestChoice(Node node) {
        Set<Object> path = new HashSet<>();
        for (Node n = node.parent; n != null; n = n.parent) path.add(n.stack.key());
        boolean top = isTop(node);
        steps(node.stack, top ? 0 : 1, path, top);
        RecipeView best = bestMemo.get(node.stack.key());
        if (best == null) return !top && costMemo.containsKey(node.stack.key()) ? -1 : defaultChoice(node);
        for (int i = 0; i < node.options.size(); i++) if (node.options.get(i).recipe == best) return i;
        return defaultChoice(node);
    }

    /**
     * Наименьшее число шагов крафта, чтобы получить ресурс. Сырьё стоит ноль. Результат запоминается на время
     * жизни дерева, поэтому при построении по частям прерванный поиск продолжается с найденного.
     */
    private int steps(Stack stack, int depth, Set<Object> path, boolean target) {
        Object key = stack.key();
        // запас самого предмета, ради которого всё делается, раньше круга не считается: слиток из пыли из слитка
        if (path.contains(key)) return FAR;
        if (!target && pool != null && pool.getOrDefault(key, 0L) > 0) return 0;
        // то, что закажет сеть, шагов игрока не требует
        if (!target && craftSet.contains(key)) return 0;
        Integer known = costMemo.get(key);
        if (known != null) return known;
        if (depth >= SHORT_DEPTH) return FAR;
        if (loaded.size() >= SHORT_ITEMS && !loaded.containsKey(key)) return FAR;
        Loaded info = loaded(stack);
        String namespace = stack.namespace();

        // первый проход без рекурсии: какие рецепты вообще годятся и есть ли среди них «родной»
        List<Candidate> usable = new ArrayList<>(), recycling = new ArrayList<>();
        boolean small = small(stack);
        boolean own = false, share = false;
        for (Candidate c : info.candidates()) {
            if (usable.size() >= SHORT_OPTIONS) break;
            boolean skip = false, reversible = c.unpacking();
            for (Ing ing : c.inputs()) {
                if (ing.isEmpty() || ing.options.isEmpty()) continue;
                boolean allOnPath = true, allReverse = true;
                for (Stack o : ing.options) {
                    if (o.key().equals(key)) skip = true;
                    if (!path.contains(o.key())) allOnPath = false;
                    if (!info.madeFromThis().contains(o.key())) allReverse = false;
                }
                if (allOnPath) skip = true;
                if (allReverse && c.singleKind()) reversible = true;
            }
            if (skip || c.transfer() || c.side()) continue;
            boolean packing = packing(c, stack);
            // те же правила пары, что в loadOptions
            reversible = packing || c.unpacking() || reversible && !c.fromNature() && !(isStorage(stack) && joins(c, key));
            boolean part = small && reversible && isShare(c, stack);
            if (reversible && !part) continue;
            share |= part;
            if (c.recycling()) {
                recycling.add(c);
                continue;
            }
            usable.add(c);
            if (part || (c.recipe().id() != null && c.recipe().id().getNamespace().equals(namespace))) own = true;
        }
        // переработка изделий, только если другого пути нет
        if (usable.isEmpty()) usable.addAll(recycling.subList(0, Math.min(recycling.size(), SHORT_OPTIONS)));
        // те же правила сырья, что и в обычном выборе: рецептов нет или предмет добывается в мире
        boolean mined = !target && !share && (world.nature(stack) != null || isOre(stack));
        if (usable.isEmpty() || mined || (!target && !own && !info.sources().isEmpty() && !isMetal(stack))) {
            costMemo.put(key, 0);
            return 0;
        }

        int best = Integer.MAX_VALUE;
        RecipeView bestRecipe = null;
        path.add(key);
        try {
            for (Candidate c : usable) {
                // машину сначала надо построить: это тоже шаги, и чем выше ступень, тем больше
                Machines.Need need = world.need(c.category(), c.recipe());
                int total = need == null ? 1 : 2 + need.stage();
                Set<Object> seen = new HashSet<>();
                for (Ing ing : c.inputs()) {
                    if (ing.isEmpty() || ing.options.isEmpty()) continue;
                    Stack pick = pick(null, ing, path);
                    if (!seen.add(pick.key())) continue;
                    total += steps(pick, depth + 1, path, false);
                    if (total >= best) break;
                }
                if (total < best) {
                    best = total;
                    bestRecipe = c.recipe();
                }
            }
        } finally {
            path.remove(key);
        }
        costMemo.put(key, best);
        if (bestRecipe != null) bestMemo.put(key, bestRecipe);
        return best;
    }

    /**
     * Выбор пишется по id ресурса и действует во всех его узлах (калькулятор темпа, цель и новое дерево берут его отовсюду):
     * остальные узлы этого ресурса берут выбор заново, чтобы дерево сразу показывало то же, что они повторят.
     */
    private void resetSameResource(Node changed) {
        String id = changed.stack.id().toString();
        java.util.ArrayDeque<Node> queue = new java.util.ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            Node n = queue.poll();
            if (n != changed && n.options != null && n.stack.id().toString().equals(id)) {
                n.choice = -2;
                n.children.clear();
                continue;
            }
            queue.addAll(n.children);
        }
    }

    /** Следующий рецепт узла; после последнего идёт «сырьё». */
    public void cycleChoice(Node node, int dir) {
        if (node.options == null || node.options.isEmpty()) return;
        int n = node.options.size();
        int next = node.choice + dir;
        if (next >= n) next = -1;
        if (next < -1) next = n - 1;
        node.choice = next;
        picks.put(node.stack.id().toString(), next < 0 ? Pick.RAW : Pick.of(node.options.get(next).recipe));
        node.children.clear();
        resetSameResource(node);
        // выбор в дереве запоминается: следующее дерево и быстрый крафт возьмут тот же рецепт
        Option chosen = node.chosen();
        RecipeDefaults.remember(node.stack, chosen == null ? null : chosen.category, chosen == null ? null : chosen.recipe);
        recompute();
    }

    public void setAmount(long value) {
        amount = Math.max(1, Math.min(9999, value));
        recompute();
    }

    public int missingKinds() {
        return raw.size();
    }

    /**
     * Всё, от чего зависит выбор и раскрытие узлов помимо рецептов и инвентаря: настройка автокрафта и данные
     * «сеть сделает». Деревья целей и общая сумма пересобираются, когда это число меняется.
     */
    public static long inputsVersion() {
        long h = Config.get().treeAutocraft ? 1 : 0;
        h = h * 1_000_003L + Ae2Terminal.craftableVersion();
        h = h * 1_000_003L + Stations.version();
        return h;
    }
}
