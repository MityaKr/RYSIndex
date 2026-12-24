package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import works.repka.ryscore.builds.BuildsForTest;
import works.repka.ryscore.rate.RateSource;
import works.repka.ryscore.theme.Theme;
import works.repka.rysindex.model.Category;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.ItemRes;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.model.Stack;
import works.repka.rysindex.runtime.CraftTree.Node;

/** Какой рецепт дерево и план берут сами: самородки, блоки, переплавка инструментов. */
class CraftTreeChoiceTest {
    private static final Category CRAFTING = category("minecraft:crafting"), SMELTING = category("minecraft:smelting"),
        WASHING = category("create:splashing"), MILL = category("rysmachines:machine/eod/ore_mill");

    private final Fake world = new Fake();

    /** Каждый тест начинает без поставщика построек, как в сборке, где машины на другом моде. */
    @BeforeEach
    @AfterEach
    void noBuilds() {
        BuildsForTest.reset();
    }

    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // без мира теги пусты: ставим те, что даёт NeoForge
        Map<TagKey<Item>, List<Holder<Item>>> tags = new HashMap<>();
        tag(tags, "c:nuggets", Items.IRON_NUGGET, Items.GOLD_NUGGET);
        tag(tags, "c:ingots", Items.IRON_INGOT, Items.GOLD_INGOT);
        tag(tags, "c:storage_blocks", Items.IRON_BLOCK, Items.HAY_BLOCK);
        tag(tags, "c:raw_materials", Items.RAW_IRON);
        BuiltInRegistries.ITEM.bindTags(tags);
    }

    /** Железо, как в игре; рецепты плавки инструментов стоят после верстака, как категории. */
    @BeforeEach
    void iron() {
        craft("minecraft:iron_nugget", Items.IRON_NUGGET, 9, Items.IRON_INGOT);
        craft("minecraft:iron_ingot_from_nuggets", Items.IRON_INGOT, 1, repeat(Items.IRON_NUGGET, 9));
        craft("minecraft:iron_ingot_from_iron_block", Items.IRON_INGOT, 9, Items.IRON_BLOCK);
        craft("minecraft:iron_block", Items.IRON_BLOCK, 1, repeat(Items.IRON_INGOT, 9));
        craft("minecraft:iron_pickaxe", Items.IRON_PICKAXE, 1, Items.IRON_INGOT, Items.IRON_INGOT, Items.IRON_INGOT, Items.STICK, Items.STICK);
        craft("minecraft:stick", Items.STICK, 4, Items.OAK_PLANKS, Items.OAK_PLANKS);
        craft("minecraft:lantern", Items.LANTERN, 1, join(repeat(Items.IRON_NUGGET, 8), Items.TORCH));
        smeltTools();
    }

    private void smeltTools() {
        world.add(new Recipe("minecraft:iron_nugget_from_smelting", SMELTING, 200, Items.IRON_NUGGET, 1,
            List.of(any(Items.IRON_PICKAXE, Items.IRON_SWORD, Items.IRON_HORSE_ARMOR, Items.CHAINMAIL_HELMET))));
    }

    private void smeltRaw() {
        smelt("minecraft:iron_ingot_from_smelting_raw_iron", Items.IRON_INGOT, Items.RAW_IRON);
    }

    @Test
    void nuggetWithIngotsInTheBackpack() {
        smeltRaw();
        world.have.put(Items.IRON_INGOT, 64);
        world.have.put(Items.STICK, 24);
        CraftTree tree = tree(Items.LANTERN);
        Node nugget = child(tree.root, Items.IRON_NUGGET);
        assertRecipe("minecraft:iron_nugget", nugget);
        assertTrue(child(nugget, Items.IRON_INGOT).satisfied());
        assertEquals(1, nugget.crafts);
    }

    @Test
    void nuggetWithoutIngots() {
        smeltRaw();
        Node nugget = child(tree(Items.LANTERN).root, Items.IRON_NUGGET);
        assertRecipe("minecraft:iron_nugget", nugget);
        Node ingot = child(nugget, Items.IRON_INGOT);
        assertRecipe("minecraft:iron_ingot_from_smelting_raw_iron", ingot);
        assertNull(child(ingot, Items.RAW_IRON).chosen());
        // и когда самородок сам цель
        assertRecipe("minecraft:iron_nugget", tree(Items.IRON_NUGGET).root);
    }

    @Test
    void pickaxeInTheBackpackIsNotMelted() {
        smeltRaw();
        world.have.put(Items.IRON_PICKAXE, 1);
        assertRecipe("minecraft:iron_nugget", child(tree(Items.LANTERN).root, Items.IRON_NUGGET));
        assertRecipe("minecraft:iron_nugget", tree(Items.IRON_NUGGET).root);
    }

    @Test
    void foreignWashingDoesNotBeatTheIngot() {
        smeltRaw();
        world.states.put(WASHING, Stations.State.UNKNOWN);
        world.add(new Recipe("create:splashing/crushed_raw_iron", WASHING, 100, Items.IRON_NUGGET, 9, List.of(any(Items.GRAVEL))));
        assertRecipe("minecraft:iron_nugget", child(tree(Items.LANTERN).root, Items.IRON_NUGGET));
    }

    @Test
    void blockIngotNuggetHasNoLoop() {
        // других путей к железу нет: слиток только из самородков и блока
        world.recipes.removeIf(r -> r.category == SMELTING);
        Node nugget = child(tree(Items.LANTERN).root, Items.IRON_NUGGET);
        assertNull(nugget.chosen());
        assertNull(tree(Items.IRON_INGOT).root.chosen());
        assertNull(tree(Items.IRON_BLOCK).root.chosen());
        // слиток на руках снимает вопрос, откуда он
        world.have.put(Items.IRON_INGOT, 1);
        CraftTree tree = tree(Items.LANTERN);
        assertRecipe("minecraft:iron_nugget", child(tree.root, Items.IRON_NUGGET));
        // одного слитка на два фонаря мало: круг из недостающих слитков не начинается
        tree.setAmount(2);
        assertNull(child(tree.root, Items.IRON_NUGGET).chosen());
    }

    @Test
    void ingotStillComesFromOreNotFromTheBlock() {
        smeltRaw();
        world.have.put(Items.IRON_BLOCK, 64);
        assertRecipe("minecraft:iron_ingot_from_smelting_raw_iron", tree(Items.IRON_INGOT).root);
    }

    @Test
    void wheatStaysRawAndHayIsUsedOnlyWhenItCoversTheNeed() {
        craft("minecraft:wheat", Items.WHEAT, 9, Items.HAY_BLOCK);
        craft("minecraft:hay_block", Items.HAY_BLOCK, 1, repeat(Items.WHEAT, 9));
        craft("minecraft:bread", Items.BREAD, 1, repeat(Items.WHEAT, 3));
        assertNull(child(tree(Items.BREAD).root, Items.WHEAT).chosen());
        world.have.put(Items.HAY_BLOCK, 1);
        CraftTree tree = tree(Items.BREAD);
        assertRecipe("minecraft:wheat", child(tree.root, Items.WHEAT));
        tree.setAmount(4);
        assertNull(child(tree.root, Items.WHEAT).chosen());
    }

    @Test
    void meltingIsTakenOnlyWhenNothingElseExists() {
        world.recipes.clear();
        smeltTools();
        assertRecipe("minecraft:iron_nugget_from_smelting", tree(Items.IRON_NUGGET).root);
    }

    @Test
    void productsAreNotBrokenDownForMaterial() {
        smeltRaw();
        craft("minecraft:piston", Items.PISTON, 1, Items.OAK_PLANKS, Items.COBBLESTONE, Items.IRON_INGOT, Items.REDSTONE);
        world.add(new Recipe("othermod:crush_piston", WASHING, 100, Items.IRON_INGOT, 1, List.of(any(Items.PISTON))));
        world.add(new Recipe("othermod:melt_pickaxe", WASHING, 100, Items.IRON_INGOT, 2, List.of(any(Items.IRON_PICKAXE), any(Items.SAND))));
        world.have.put(Items.PISTON, 1);
        world.have.put(Items.IRON_PICKAXE, 1);
        world.have.put(Items.SAND, 1);
        assertRecipe("minecraft:iron_ingot_from_smelting_raw_iron", tree(Items.IRON_INGOT).root);
    }

    /** Молот на верстаке остаётся у игрока: пластина из молота и слитка это обычный рецепт. */
    @Test
    void toolUsedAtTheTableIsNotRecycling() {
        craft("minecraft:heavy_weighted_pressure_plate", Items.HEAVY_WEIGHTED_PRESSURE_PLATE, 1, Items.IRON_AXE, Items.IRON_INGOT);
        assertRecipe("minecraft:heavy_weighted_pressure_plate", tree(Items.HEAVY_WEIGHTED_PRESSURE_PLATE).root);
    }

    @Test
    void playerChoiceAndDefaultRecipeWin() {
        smeltRaw();
        CraftTree tree = tree(Items.LANTERN);
        Recipe melting = world.recipe("minecraft:iron_nugget_from_smelting");
        tree.choose(child(tree.root, Items.IRON_NUGGET), melting);
        assertRecipe("minecraft:iron_nugget_from_smelting", child(tree.root, Items.IRON_NUGGET));

        world.preferred.put(Items.IRON_NUGGET, RecipeRef.of(SMELTING, melting));
        Node nugget = child(tree(Items.LANTERN).root, Items.IRON_NUGGET);
        assertRecipe("minecraft:iron_nugget_from_smelting", nugget);
        assertEquals(2, nugget.options.size());
    }

    @Test
    void shortestDoesNotMeltTools() {
        smeltRaw();
        CraftTree tree = tree(Items.LANTERN);
        tree.setShortest(true);
        assertRecipe("minecraft:iron_nugget", child(tree.root, Items.IRON_NUGGET));
        world.have.put(Items.IRON_PICKAXE, 1);
        tree = tree(Items.LANTERN);
        tree.setShortest(true);
        assertRecipe("minecraft:iron_nugget", child(tree.root, Items.IRON_NUGGET));
    }

    @Test
    void planModesDoNotMeltTools() {
        smeltRaw();
        Node nugget = child(tree(Items.LANTERN).root, Items.IRON_NUGGET);
        for (Planner.Mode mode : List.of(Planner.Mode.FAST, Planner.Mode.CHEAP)) {
            int best = Planner.pick(nugget, mode);
            assertEquals("minecraft:iron_nugget", nugget.options.get(best).recipe.id().toString());
        }
    }

    /** Прежние обычные случаи: кирка, палки, доски и чужой рецепт у предмета, который добывается в мире. */
    @Test
    void usualTreesAreTheSame() {
        smeltRaw();
        planks();
        Node root = tree(Items.IRON_PICKAXE).root;
        assertRecipe("minecraft:iron_pickaxe", root);
        assertRecipe("minecraft:iron_ingot_from_smelting_raw_iron", child(root, Items.IRON_INGOT));
        Node stick = child(root, Items.STICK);
        assertRecipe("minecraft:stick", stick);
        assertRecipe("minecraft:oak_planks", child(stick, Items.OAK_PLANKS));
    }

    /** Бревно в доски и доски в палки это изготовление, а не разборка: дерево доходит до бревна само. */
    @Test
    void planksComeFromLogs() {
        planks();
        assertRecipe("minecraft:oak_planks", tree(Items.OAK_PLANKS).root);
        craft("minecraft:chest", Items.CHEST, 1, repeat(Items.OAK_PLANKS, 8));
        for (int logs : new int[] {0, 1, 64}) {
            world.have.put(Items.OAK_LOG, logs);
            for (boolean shortest : new boolean[] {false, true}) {
                CraftTree tree = tree(Items.CHEST);
                if (shortest) tree.setShortest(true);
                Node planks = child(tree.root, Items.OAK_PLANKS);
                assertRecipe("minecraft:oak_planks", planks);
                assertEquals(2, planks.crafts);
                assertNull(child(planks, Items.OAK_LOG).chosen());
            }
        }
    }

    /** Блок в слитки остаётся разборкой и без обратного рецепта: по тегу хранилища или по самому слитку. */
    @Test
    void storageBlockIsStillNotTheWay() {
        craft("minecraft:gold_ingot_from_gold_block", Items.GOLD_INGOT, 9, Items.GOLD_BLOCK);
        assertNull(tree(Items.GOLD_INGOT).root.chosen());
        assertTrue(tree(Items.GOLD_INGOT).root.options.get(0).reversible);
        craft("minecraft:wheat", Items.WHEAT, 9, Items.HAY_BLOCK);
        assertNull(tree(Items.WHEAT).root.chosen());
    }

    private void planks() {
        craft("minecraft:oak_planks", Items.OAK_PLANKS, 4, Items.OAK_LOG);
    }

    // ---- машины из блоков ----

    /** Слиток: промывка своего мода на неизвестной станции и процесс машины, открытый с этой ступени. */
    private void ingotWays(int stage) {
        world.recipes.clear();
        world.states.put(WASHING, Stations.State.UNKNOWN);
        world.add(new Recipe("minecraft:iron_ingot_from_washing", WASHING, 100, Items.IRON_INGOT, 1, List.of(any(Items.GRAVEL))));
        world.add(new Recipe("eod:iron_ingot", MILL, 100, Items.IRON_INGOT, 1, List.of(any(Items.RAW_IRON)), stage));
    }

    @Test
    void builtMachineIsAStationYouHave() {
        ingotWays(1);
        BuildsForTest.Fake builds = BuildsForTest.with("eod:ore_mill", 3);
        assertRecipe("minecraft:iron_ingot_from_washing", tree(Items.IRON_INGOT).root);
        assertEquals(Stations.State.UNKNOWN, Machines.state(MILL));
        int before = Machines.answers();
        builds.build("eod:ore_mill", 1);
        assertNotEquals(before, Machines.answers());
        assertEquals(Stations.State.OWNED, Machines.state(MILL));
        Node ingot = tree(Items.IRON_INGOT).root;
        assertRecipe("eod:iron_ingot", ingot);
        assertNull(ingot.toBuild);
        assertFalse(ingot.stationMissing);
    }

    @Test
    void unbuiltMachineIsAWayThatAsksToBuildFirst() {
        ingotWays(2);
        world.recipes.remove(0);
        BuildsForTest.with("eod:ore_mill", 3);
        Node ingot = tree(Items.IRON_INGOT).root;
        assertRecipe("eod:iron_ingot", ingot);
        assertFalse(ingot.stationMissing);
        assertEquals(new Machines.Need(ResourceLocation.parse("eod:ore_mill"), 2), ingot.toBuild);
    }

    @Test
    void processOfAHigherStageIsNotYoursYet() {
        ingotWays(2);
        BuildsForTest.Fake builds = BuildsForTest.with("eod:ore_mill", 3);
        builds.build("eod:ore_mill", 1);
        assertEquals(Stations.State.OWNED, Machines.state(MILL));
        CraftTree tree = tree(Items.IRON_INGOT);
        assertRecipe("minecraft:iron_ingot_from_washing", tree.root);
        tree.choose(tree.root, world.recipe("eod:iron_ingot"));
        assertEquals(2, tree.root.toBuild.stage());
        builds.build("eod:ore_mill", 2);
        assertRecipe("eod:iron_ingot", tree(Items.IRON_INGOT).root);
        assertNull(tree(Items.IRON_INGOT).root.toBuild);
    }

    /** Без поставщика построек категории машин те же, что до 0.3.22: состояние решают обычные правила станций. */
    @Test
    void withoutBuildsNothingChanges() {
        Category mmr = category("modular_machinery_reborn:kinetic_foundry");
        for (Category c : List.of(MILL, mmr, CRAFTING, SMELTING)) {
            assertNull(Machines.build(c));
            assertNull(Machines.state(c));
            assertEquals(-1, Machines.built(c));
        }
        assertEquals(0, Machines.answers());
        for (Stations.State state : Stations.State.values()) {
            for (int stage : new int[] {1, 2}) {
                ingotWays(stage);
                world.states.put(MILL, state);
                Node ingot = tree(Items.IRON_INGOT).root;
                assertRecipe(state == Stations.State.OWNED ? "eod:iron_ingot" : "minecraft:iron_ingot_from_washing", ingot);
                world.recipes.remove(0);
                ingot = tree(Items.IRON_INGOT).root;
                assertRecipe("eod:iron_ingot", ingot);
                assertNull(ingot.toBuild);
                assertEquals(state == Stations.State.MISSING, ingot.stationMissing);
            }
        }
    }

    /** Поставщик есть, но этой машины не знает: тоже обычные правила. */
    @Test
    void unknownBuildIsAnOrdinaryStation() {
        BuildsForTest.with("eod:other", 1).build("eod:other", 1);
        assertNull(Machines.state(MILL));
        assertNull(Machines.state(category("rysmachines:structure")));
        assertNull(Machines.idOf(ResourceLocation.parse("rysmachines:machine/eod")));
        assertEquals(ResourceLocation.parse("eod:deep/mill"), Machines.idOf(ResourceLocation.parse("rysmachines:machine/eod/deep/mill")));
    }

    @Test
    void rateOpensAtTheBuiltStage() {
        RatePrefs prefs = new RatePrefs();
        assertEquals(1, RateCalc.stage(3, 0, 1, null, prefs));
        assertEquals(2, RateCalc.stage(3, 2, 1, null, prefs));
        // процесс открыт выше построенного: показывается ступень, на которой он пойдёт
        assertEquals(3, RateCalc.stage(3, 1, 3, null, prefs));
        // своя ступень шага главнее всего
        assertEquals(1, RateCalc.stage(3, 2, 1, 1, prefs));
        prefs.stage = 1;
        prefs.stageChosen = true;
        assertEquals(1, RateCalc.stage(3, 2, 1, null, prefs));
        prefs.stage = 3;
        assertEquals(3, RateCalc.stage(3, 2, 1, null, prefs));
        assertEquals(2, RateCalc.stage(2, 0, 1, null, prefs));
    }

    // ---- мир теста ----

    private CraftTree tree(Item target) {
        CraftTree tree = new CraftTree(new ItemRes(new ItemStack(target)), world);
        tree.recompute();
        return tree;
    }

    private static Node child(Node node, Item item) {
        for (Node c : node.children) if (c.stack.key() == item) return c;
        throw new AssertionError("нет узла " + item + " под " + node.stack.id());
    }

    private static void assertRecipe(String id, Node node) {
        assertNotNull(node.chosen(), "сырьё вместо " + id);
        assertEquals(id, node.chosen().recipe.id().toString());
    }

    private void craft(String id, Item out, int count, Item... in) {
        world.add(new Recipe(id, CRAFTING, 0, out, count, Arrays.stream(in).map(CraftTreeChoiceTest::any).toList()));
    }

    private void smelt(String id, Item out, Item in) {
        world.add(new Recipe(id, SMELTING, 200, out, 1, List.of(any(in))));
    }

    private static Ing any(Item... items) {
        List<Stack> options = new ArrayList<>();
        for (Item i : items) options.add(new ItemRes(new ItemStack(i)));
        return new Ing(options, null);
    }

    private static Item[] repeat(Item item, int n) {
        Item[] out = new Item[n];
        Arrays.fill(out, item);
        return out;
    }

    private static Item[] join(Item[] a, Item b) {
        Item[] out = Arrays.copyOf(a, a.length + 1);
        out[a.length] = b;
        return out;
    }

    private static Category category(String id) {
        return new Category(ResourceLocation.parse(id), Component.literal(id), null, 0);
    }

    private static void tag(Map<TagKey<Item>, List<Holder<Item>>> tags, String id, Item... items) {
        List<Holder<Item>> holders = new ArrayList<>();
        for (Item i : items) holders.add(BuiltInRegistries.ITEM.wrapAsHolder(i));
        tags.put(TagKey.create(Registries.ITEM, ResourceLocation.parse(id)), holders);
    }

    /** Печи у игрока нет, верстак есть: как на снимке, с которого всё началось. */
    private static final class Fake extends CraftTree.World {
        final List<Recipe> recipes = new ArrayList<>();
        final Map<Item, Integer> have = new HashMap<>();
        final Map<Category, Stations.State> states = new HashMap<>(Map.of(CRAFTING, Stations.State.OWNED,
            SMELTING, Stations.State.MISSING, WASHING, Stations.State.OWNED));
        final Map<Item, RecipeRef> preferred = new HashMap<>();

        void add(Recipe r) {
            recipes.add(r);
        }

        Recipe recipe(String id) {
            return recipes.stream().filter(r -> r.id.toString().equals(id)).findFirst().orElseThrow();
        }

        @Override
        List<Snapshot.Entry> consuming(Stack stack) {
            return recipes.stream().filter(r -> r.in.stream().anyMatch(i -> i.accepts(stack)))
                .map(r -> new Snapshot.Entry(r.category, r)).toList();
        }

        @Override
        List<Lookup.Group> producing(Stack stack) {
            Map<Category, List<RecipeView>> groups = new LinkedHashMap<>();
            for (Category c : List.of(CRAFTING, SMELTING, WASHING, MILL)) groups.put(c, new ArrayList<>());
            for (Recipe r : recipes) if (r.out.key().equals(stack.key())) groups.get(r.category).add(r);
            return groups.entrySet().stream().map(e -> new Lookup.Group(e.getKey(), e.getValue())).toList();
        }

        @Override
        Map<Item, Integer> inventory() {
            return have;
        }

        @Override
        Map<Item, Long> storages() {
            return Map.of();
        }

        @Override
        Stations.State station(Category category) {
            Stations.State built = Machines.state(category);
            return built != null ? built : states.get(category);
        }

        @Override
        Machines.Need need(Category category, RecipeView recipe) {
            return Machines.need(category, recipe);
        }

        @Override
        RecipeRef preferred(Stack stack) {
            return preferred.get(stack.key());
        }
    }

    private static final class Recipe implements RecipeView {
        final ResourceLocation id;
        final Category category;
        final int ticks;
        final Stack out;
        final List<Ing> in;
        /** Ступень машины, с которой процесс открыт; 0: темпа машина не отдаёт. */
        final int stage;

        Recipe(String id, Category category, int ticks, Item out, int count, List<Ing> in) {
            this(id, category, ticks, out, count, in, 0);
        }

        Recipe(String id, Category category, int ticks, Item out, int count, List<Ing> in, int stage) {
            this.stage = stage;
            this.id = ResourceLocation.parse(id);
            this.category = category;
            this.ticks = ticks;
            this.out = new ItemRes(new ItemStack(out, count));
            this.in = in;
        }

        @Override
        public RateSource rateSource() {
            return stage == 0 ? null : BuildsForTest.rate(id, stage, 3);
        }

        @Override
        public ResourceLocation id() {
            return id;
        }

        @Override
        public int ticks() {
            return ticks;
        }

        @Override
        public List<Ing> inputs() {
            return in;
        }

        @Override
        public List<Stack> outputs() {
            return List.of(out);
        }

        @Override
        public int width() {
            return 0;
        }

        @Override
        public int height() {
            return 0;
        }

        @Override
        public void render(GuiGraphics g, Theme theme, int x, int y, int mouseX, int mouseY, float partialTick) {}

        @Override
        public Stack stackAt(int x, int y, int mouseX, int mouseY) {
            return null;
        }
    }
}
