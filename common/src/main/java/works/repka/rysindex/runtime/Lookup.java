package works.repka.rysindex.runtime;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import works.repka.rysindex.RYSIndex;
import works.repka.rysindex.model.Category;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.model.Stack;

/** Ответы на вопросы «как получить» и «где используется» по всем источникам сразу. */
public final class Lookup {
    public enum Mode { RECIPES, USES }

    public record Group(Category category, List<RecipeView> recipes) {}

    private Lookup() {}

    public static List<Group> find(Stack stack, Mode mode) {
        Snapshot snap = Indexer.snapshot();
        Map<Category, List<RecipeView>> groups = new LinkedHashMap<>();
        List<Snapshot.Entry> entries = mode == Mode.RECIPES ? snap.producing(stack) : snap.consuming(stack);
        // подтип ресурса считается один раз на запрос, а не на каждый рецепт
        Foreign.Source subtypes = Foreign.get();
        Object want = subtypes == null ? null : subtypes.subtypeUid(stack);
        // JEI не знает подтипа (мод его не зарегистрировал), но у предмета свои данные: сверяем данные целиком
        boolean byData = want == null && stack instanceof works.repka.rysindex.model.ItemRes focus && !focus.stack.getComponentsPatch().isEmpty();
        // один проход по рецептам ресурса, затем категории в их порядке
        Map<Category, List<RecipeView>> matched = new java.util.HashMap<>();
        for (Snapshot.Entry e : entries) {
            if (!matches(e.recipe(), stack, mode, subtypes, want, byData)) continue;
            matched.computeIfAbsent(e.category(), k -> new ArrayList<>()).add(e.recipe());
        }
        if (!matched.isEmpty()) {
            for (Category c : snap.categories) {
                List<RecipeView> list = matched.get(c);
                if (list != null) groups.put(c, list);
            }
        }
        if (mode == Mode.USES) {
            // станция: показываем всё, что на ней делается
            for (Category c : snap.stationOf(stack)) {
                List<RecipeView> all = snap.recipes(c);
                if (all.isEmpty()) continue;
                List<RecipeView> group = groups.computeIfAbsent(c, k -> new ArrayList<>());
                if (group.isEmpty()) {
                    group.addAll(all);
                } else {
                    // станция сама бывает ингредиентом (верстак в рецепте крафтера): без повторов
                    java.util.Set<RecipeView> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
                    seen.addAll(group);
                    for (RecipeView r : all) if (seen.add(r)) group.add(r);
                }
            }
        }
        Foreign.Source foreign = Foreign.get();
        if (foreign != null) {
            try {
                // источник не повторяет только то, что наш индекс нашёл для этого ресурса (раскладки уступают JEI сами)
                Map<net.minecraft.resources.ResourceLocation, java.util.Set<net.minecraft.resources.ResourceLocation>> shown = null;
                if (!legacyForeignDedup) {
                    shown = new java.util.HashMap<>();
                    for (Map.Entry<Category, List<RecipeView>> m : matched.entrySet()) {
                        for (RecipeView r : m.getValue()) {
                            if (r.id() == null || r instanceof works.repka.rysindex.content.NativeRecipe n && n.fromLayout) continue;
                            shown.computeIfAbsent(m.getKey().id, k -> new java.util.HashSet<>()).add(r.id());
                        }
                    }
                }
                // категории с одинаковым id из разных источников показываются одной вкладкой
                for (Group g : foreign.find(stack, mode, snap, shown)) {
                    groups.computeIfAbsent(g.category(), k -> new ArrayList<>()).addAll(g.recipes());
                }
            } catch (Throwable t) {
                RYSIndex.LOG.warn("Source {} did not answer the recipe request", foreign.name(), t);
            }
        }
        // сведения модов семьи (магазин и награды книги квестов): на лету, как источник JEI, в снимок не попадают
        for (Group g : Links.groups(stack, mode)) {
            groups.computeIfAbsent(g.category(), k -> new ArrayList<>()).addAll(g.recipes());
        }
        List<Group> out = preferOriginals(groups);
        java.util.Set<Category> pours = mode == Mode.RECIPES && stack.item().isEmpty() ? poursLast(out, r -> CraftTree.pours(stack, r)) : java.util.Set.of();
        out.sort(java.util.Comparator.comparingInt(g -> CategoryOrder.place(rank(g.category(), stack, mode, snap), pours.contains(g.category()))));
        if (mode == Mode.RECIPES && !(stack instanceof works.repka.rysindex.model.ItemRes)) {
            // существо из JEI (пчела Productive Bees) получается из яйца призыва: его рецепты показываем следом
            Stack egg = spawnEggOf(stack, snap);
            if (egg != null) {
                java.util.Set<Category> have = new java.util.HashSet<>();
                for (Group g : out) have.add(g.category());
                for (Group g : find(egg, Mode.RECIPES)) {
                    if (have.add(g.category())) out.add(g);
                }
            }
        }
        return out;
    }

    /**
     * Внутри групп ставит слив из тары после остальных рецептов.
     * @return категории, где кроме слива ничего нет
     */
    static java.util.Set<Category> poursLast(List<Group> groups, java.util.function.Predicate<RecipeView> pour) {
        java.util.Set<Category> only = new java.util.HashSet<>();
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            // чтение раскладки чужого рецепта стоит времени: первый же настоящий рецепт говорит, что группа не о сливе
            if (g.recipes().isEmpty() || !pour.test(g.recipes().get(0))) continue;
            List<RecipeView> real = new ArrayList<>(), poured = new ArrayList<>();
            for (RecipeView r : g.recipes()) (pour.test(r) ? poured : real).add(r);
            if (real.isEmpty()) {
                only.add(g.category());
                continue;
            }
            real.addAll(poured);
            groups.set(i, new Group(g.category(), real));
        }
        return only;
    }

    /** Для сверки в автотесте: старая сверка повторов с источником по всем нашим рецептам категории. */
    public static volatile boolean legacyForeignDedup;

    /**
     * Яйцо призыва существа из источника: предмет-яйцо, в данных которого записан этот вид
     * ({@code entity_data.type}, так яйца Productive Bees хранят вид пчелы), или обычное яйцо этого типа существа.
     */
    @org.jetbrains.annotations.Nullable
    static Stack spawnEggOf(Stack stack, Snapshot snap) {
        net.minecraft.resources.ResourceLocation id;
        try {
            id = stack.id();
        } catch (Throwable t) {
            return null;
        }
        if (id == null) return null;
        String want = id.toString();
        for (Stack s : snap.stacks) {
            if (!(s instanceof works.repka.rysindex.model.ItemRes item) || !(item.stack.getItem() instanceof net.minecraft.world.item.SpawnEggItem)) continue;
            net.minecraft.world.item.component.CustomData data = item.stack.get(net.minecraft.core.component.DataComponents.ENTITY_DATA);
            if (data != null && want.equals(data.getUnsafe().getString("type"))) return s;
        }
        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        net.minecraft.world.item.SpawnEggItem egg = type == null ? null : net.minecraft.world.item.SpawnEggItem.byId(type);
        return egg == null ? null : works.repka.rysindex.model.ItemRes.of(new net.minecraft.world.item.ItemStack(egg));
    }

    /** Порядок вкладок: см. {@link CategoryOrder}. Служебные категории (содержимое пакетов и подобное) берутся из настроек. */
    private static int rank(Category c, Stack stack, Mode mode, Snapshot snap) {
        return CategoryOrder.rank(c.id.getNamespace(), c.id.getPath(), mode == Mode.USES && isStation(c, stack, snap),
            c instanceof Links.LinkCategory, RYSIndex.MOD_ID, Config.get().serviceCategories);
    }

    private static boolean isStation(Category c, Stack stack, Snapshot snap) {
        for (Stack st : c.stations) if (st.key().equals(stack.key())) return true;
        for (Category own : snap.stationOf(stack)) if (own.id.equals(c.id)) return true;
        return false;
    }

    /**
     * Наша раскладка рецепта мода уступает виду JEI: если JEI показывает рецепт с тем же id (в любой категории),
     * наш вариант убирается. Свой остаётся только там, где у рецепта нет оригинального вида.
     */
    private static List<Group> preferOriginals(Map<Category, List<RecipeView>> groups) {
        java.util.Set<net.minecraft.resources.ResourceLocation> original = new java.util.HashSet<>();
        for (List<RecipeView> list : groups.values()) {
            for (RecipeView r : list) if (!(r instanceof works.repka.rysindex.content.NativeRecipe) && r.id() != null) original.add(r.id());
        }
        List<Group> out = new ArrayList<>();
        groups.forEach((c, list) -> {
            List<RecipeView> kept = new ArrayList<>(list.size());
            for (RecipeView r : list) {
                if (r instanceof works.repka.rysindex.content.NativeRecipe n && n.fromLayout && r.id() != null && original.contains(r.id())) continue;
                kept.add(r);
            }
            if (!kept.isEmpty()) out.add(new Group(c, kept));
        });
        return out;
    }

    public static List<Group> category(Category category) {
        Snapshot snap = Indexer.snapshot();
        List<RecipeView> own = snap.recipes(category);
        Foreign.Source foreign = Foreign.get();
        boolean layout = false;
        for (RecipeView r : own) layout |= r instanceof works.repka.rysindex.content.NativeRecipe n && n.fromLayout;
        if (layout && foreign != null) {
            try {
                // категория раскладки: оригинальные рецепты JEI плюс наши только там, где оригинала нет
                Map<Category, List<RecipeView>> groups = new LinkedHashMap<>();
                groups.put(category, new ArrayList<>(own));
                for (Group g : foreign.categoryById(category.id)) groups.get(category).addAll(g.recipes());
                return preferOriginals(groups);
            } catch (Throwable t) {
                RYSIndex.LOG.warn("Source {} gave no category {}", foreign.name(), category.id, t);
            }
        }
        if (!own.isEmpty()) return List.of(new Group(category, own));
        if (foreign != null) {
            try {
                return foreign.category(category);
            } catch (Throwable t) {
                RYSIndex.LOG.warn("Source {} gave no category {}", foreign.name(), category.id, t);
            }
        }
        return List.of();
    }

    public static List<Category> allCategories() {
        Snapshot snap = Indexer.snapshot();
        List<Category> out = new ArrayList<>(snap.categories);
        Foreign.Source foreign = Foreign.get();
        if (foreign != null) {
            try {
                out.addAll(foreign.categories(snap));
            } catch (Throwable t) {
                RYSIndex.LOG.warn("Source {} gave no category list", foreign.name(), t);
            }
        }
        return out;
    }

    /**
     * Рецепт подходит к ресурсу с учётом подтипа: контроллер «Улья-матки» не путается с остальными контроллерами,
     * книга Patchouli с другими книгами. Ингредиент без данных («любой контроллер») подходит всем подтипам.
     */
    private static boolean matches(RecipeView recipe, Stack stack, Mode mode, Foreign.Source foreign, Object want, boolean byData) {
        if (mode == Mode.RECIPES) {
            for (Stack o : recipe.outputs()) {
                if (o.key().equals(stack.key()) && sameKind(o, stack, want, byData, foreign)) return true;
            }
            return false;
        }
        for (Ing in : recipe.inputs()) {
            if (!in.accepts(stack)) continue;
            if (want == null && !byData) return true;
            for (Stack o : in.options) {
                if (!o.key().equals(stack.key())) continue;
                if (generic(o) || sameKind(o, stack, want, byData, foreign)) return true;
            }
        }
        return false;
    }

    private static boolean sameKind(Stack candidate, Stack focus, Object want, boolean byData, Foreign.Source foreign) {
        if (want != null) return want.equals(foreign.subtypeUid(candidate));
        if (byData) return candidate.same(focus);
        return true;
    }

    /** Ингредиент без своих данных: подходит любому подтипу предмета. */
    private static boolean generic(Stack option) {
        return option instanceof works.repka.rysindex.model.ItemRes item && item.stack.getComponentsPatch().isEmpty();
    }

    /** Число рецептов без построения полного списка: для линзы и подсказок. */
    public static int countNative(Stack stack, Mode mode) {
        Snapshot snap = Indexer.snapshot();
        return (mode == Mode.RECIPES ? snap.producing(stack) : snap.consuming(stack)).size();
    }
}
