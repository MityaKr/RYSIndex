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

        Option(Category category, RecipeView recipe, boolean reversible, boolean share, boolean recycling, boolean split) {
            this.category = category;
            this.recipe = recipe;
            this.reversible = reversible;
            this.share = share;
            this.recycling = recycling;
            this.split = split;
        }

        /** Способ, который дерево и калькулятор темпа могут взять сами. */
        public boolean usual() {
            return !reversible && !recycling;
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
        /** Откуда добывается сырьё: названия мобов, блоков или сундуков. */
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
    private record Loaded(List<Candidate> candidates, Set<Object> madeFromThis, String sources) {}

    private record Candidate(Category category, RecipeView recipe, List<Ing> inputs, boolean unpacking, boolean singleKind, boolean recycling) {}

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
    }

    private final World world;

    private final boolean deferred;
    private final long slice;
    private boolean ready = true;
    private long deadline;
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
        node.crafts = (remaining + perCraft - 1) / perCraft;
        if (node.fromInventory > 0) {
            // часть взята из запасов, остальное крафтится: взятое тоже строка итога, иначе столбец «Инвентарь» его теряет
            Leaf taken = leaves.computeIfAbsent(key, k -> new Leaf(node.stack));
            taken.need += node.fromInventory;
            taken.inventory += node.fromInventory - node.fromStorage;
            taken.storage += node.fromStorage;
        }
        long extra = node.crafts * perCraft - remaining;
        if (extra > 0) surplus.merge(key, extra, Long::sum);
        steps++;
        stations.add(option.category);
        if (world.station(option.category) == Stations.State.MISSING) {
            node.stationMissing = true;
            missingStations.add(option.category);
        } else {
            node.toBuild = world.need(option.category, option.recipe);
        }

        // одинаковые ингредиенты рецепта объединяются в один дочерний узел
        Map<Object, long[]> totals = new LinkedHashMap<>();
        Map<Object, Ing> ings = new HashMap<>();
        Map<Object, Stack> picks = new HashMap<>();
        for (Ing ing : option.recipe.inputs()) {
            if (ing.isEmpty()) continue;
            Stack pick = pick(ing);
            long per = Math.max(1, pick.amount);
            totals.computeIfAbsent(pick.key(), k -> new long[1])[0] += per * node.crafts;
            ings.putIfAbsent(pick.key(), ing);
            picks.putIfAbsent(pick.key(), pick);
        }
        List<Node> old = new ArrayList<>(node.children);
        node.children.clear();
        try {
            for (Map.Entry<Object, long[]> e : totals.entrySet()) {
                Node child = null;
                for (Node o : old) {
                    if (o.stack.key().equals(e.getKey())) {
                        child = o;
                        break;
                    }
                }
                if (child == null) child = new Node(picks.get(e.getKey()).withAmount(1), node);
                child.ing = ings.get(e.getKey());
                child.needed = e.getValue()[0];
                node.children.add(child);
                visit(child, true);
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

    /** Из взаимозаменяемых вариантов берём тот, что уже есть у игрока, иначе первый. */
    private Stack pick(Ing ing) {
        for (Stack o : ing.options) {
            if (pool.getOrDefault(o.key(), 0L) > 0) return o;
        }
        return ing.options.get(0);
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
            boolean reversible = pair || c.unpacking();
            boolean share = small && reversible && isShare(c, node.stack);
            out.add(new Option(c.category(), c.recipe(), reversible && !share, share, c.recycling(), pair && splits(c, self)));
        }
        node.sources = info.sources();
        node.options = out;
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
            if (c.unpacking() || c.recycling()) continue;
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
        return !item.isEmpty() && (item.isDamageableItem() || item.getItem() instanceof net.minecraft.world.item.AnimalArmorItem);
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
        if (deadline != 0 && System.nanoTime() > deadline) throw Pending.INSTANCE;
        boolean complete = false;
        Set<Object> madeFromThis = new HashSet<>();
        // изделия, на которые ресурс идёт вместе с другими, по рецептам их же мода: их разборка это переработка
        Set<Object> usedIn = new HashSet<>();
        List<Candidate> candidates = new ArrayList<>();
        List<String> names = new ArrayList<>();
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
                        if (names.size() < 3 && r instanceof works.repka.rysindex.content.SourceView sv) names.add(sv.name().getString());
                        continue;
                    }
                    if (candidates.size() >= 96) continue;
                    List<Ing> inputs = r.inputs();
                    int kinds = 0;
                    for (Ing ing : inputs) if (!ing.isEmpty()) kinds++;
                    if (kinds == 0) continue;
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
                    candidates.add(new Candidate(g.category(), r, inputs, unpacking, singleKind,
                        isRecycling(stack, inputs, singleKind, r.ticks() > 0, usedIn)));
                    // входы и выходы уже прочитаны; раскладка JEI нужна только для показа, а держать её
                    // у каждого кандидата каждого дерева дорого по памяти
                    r.release();
                }
            }
            complete = true;
        } catch (Throwable ignored) {
            // без рецептов узел считается сырьём
        }
        Loaded result = new Loaded(candidates, madeFromThis, String.join(", ", names));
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

    /**
     * Какой рецепт взять по умолчанию. По порядку:
     * <ol>
     *   <li>рецепт, для которого у игрока есть все ингредиенты (переработка изделий не в счёт);</li>
     *   <li>по станциям ({@link Stations}): сначала способы на станции, которая у игрока есть, потом на неизвестной
     *       (мультиблоки, категории без катализатора), способ на станции, которой нет, идёт последним. Построенная
     *       машина это станция, которая есть, если её ступени хватает рецепту ({@link Machines});</li>
     *   <li>среди способов одного уровня «родной» рецепт: из того же мода, что и сам предмет (для ванильного
     *       предмета это ванильный рецепт). Мелкая доля из целого (самородок из слитка) всегда родной;</li>
     *   <li>разборка обратимой пары (блок в слитки), если целое лежит у игрока и его хватает на всё нужное;</li>
     *   <li>если родного нет совсем, а предмет добывается в мире (дроп, лут), он считается сырьём: в больших сборках
     *       у нити или кости десятки рецептов из чужих модов, и дерево уходило в них вместо «убить паука»;</li>
     *   <li>иначе первый необратимый лучшего уровня: варианты идут в порядке категорий, верстак первым;</li>
     *   <li>переработка изделия в сырьё (переплавка кирки), только если другого пути нет.</li>
     * </ol>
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
        // уровень способа: станция есть 0, неизвестно 1, нет 2; внутри уровня родной рецепт раньше чужого
        int best = -1, bestScore = Integer.MAX_VALUE;
        int hand = -1, handScore = Integer.MAX_VALUE, last = -1, lastScore = Integer.MAX_VALUE;
        boolean anyOwn = false;
        String namespace = node.stack.namespace();
        for (int i = 0; i < node.options.size(); i++) {
            Option o = node.options.get(i);
            if (o.reversible && (!o.split || o.recycling)) continue;
            boolean isOwn = o.share || (o.recipe.id() != null && o.recipe.id().getNamespace().equals(namespace));
            int tier = switch (world.station(o.category, o.recipe)) {
                case OWNED -> 0;
                case UNKNOWN -> 1;
                case MISSING -> 2;
            };
            int score = tier * 2 + (isOwn ? 0 : 1);
            if (o.recycling) {
                if (score < lastScore) {
                    lastScore = score;
                    last = i;
                }
                continue;
            }
            if (o.reversible) {
                if (score < handScore && covered(node, o)) {
                    handScore = score;
                    hand = i;
                }
                continue;
            }
            anyOwn |= isOwn;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
            int total = 0, have = 0;
            for (Ing ing : o.recipe.inputs()) {
                if (ing.isEmpty()) continue;
                total++;
                for (Stack s : ing.options) {
                    if (pool.getOrDefault(s.key(), 0L) > 0) {
                        have++;
                        break;
                    }
                }
            }
            if (total > 0 && have == total) return i;
        }
        // руда генерируется в мире, но в sources (дроп, лут) её нет: без этого правила блок руды «делался»
        // линзой шахтёра или комбайнером, и дерево раздатчика уходило в экзотику
        if (!isTop(node) && isOre(node.stack)) return -1;
        if (best >= 0 && bestScore % 2 == 0) return best;
        if (hand >= 0 && !anyOwn) {
            node.fromHand = true;
            return hand;
        }
        if (!anyOwn && !isTop(node) && node.sources != null && !node.sources.isEmpty()) return -1;
        return best >= 0 ? best : last;
    }

    /** Хватает ли запаса игрока, чтобы закрыть узел этой разборкой целиком. */
    private boolean covered(Node node, Option o) {
        long per = perCraft(o.recipe, node.stack.key());
        long crafts = (node.remaining() + per - 1) / per;
        long need = 0;
        Object source = null;
        for (Ing ing : o.recipe.inputs()) {
            if (ing.isEmpty()) continue;
            Stack pick = pick(ing);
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
        if (!target && pool != null && pool.getOrDefault(key, 0L) > 0) return 0;
        // то, что закажет сеть, шагов игрока не требует
        if (!target && craftSet.contains(key)) return 0;
        Integer known = costMemo.get(key);
        if (known != null) return known;
        if (depth >= SHORT_DEPTH || path.contains(key)) return FAR;
        if (loaded.size() >= SHORT_ITEMS && !loaded.containsKey(key)) return FAR;
        Loaded info = loaded(stack);
        String namespace = stack.namespace();

        // первый проход без рекурсии: какие рецепты вообще годятся и есть ли среди них «родной»
        List<Candidate> usable = new ArrayList<>(), recycling = new ArrayList<>();
        boolean small = small(stack);
        boolean own = false;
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
            if (skip) continue;
            boolean share = small && reversible && isShare(c, stack);
            if (reversible && !share) continue;
            if (c.recycling()) {
                recycling.add(c);
                continue;
            }
            usable.add(c);
            if (share || (c.recipe().id() != null && c.recipe().id().getNamespace().equals(namespace))) own = true;
        }
        // переработка изделий, только если другого пути нет
        if (usable.isEmpty()) usable.addAll(recycling.subList(0, Math.min(recycling.size(), SHORT_OPTIONS)));
        // те же правила сырья, что и в обычном выборе: рецептов нет или предмет добывается в мире
        if (usable.isEmpty() || (!target && !own && !info.sources().isEmpty())) {
            costMemo.put(key, 0);
            return 0;
        }

        int best = Integer.MAX_VALUE;
        RecipeView bestRecipe = null;
        path.add(key);
        try {
            for (Candidate c : usable) {
                int total = 1;
                Set<Object> seen = new HashSet<>();
                for (Ing ing : c.inputs()) {
                    if (ing.isEmpty() || ing.options.isEmpty()) continue;
                    Stack pick = pick(ing);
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
