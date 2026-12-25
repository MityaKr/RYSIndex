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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import works.repka.ryscore.builds.BuildsForTest;
import works.repka.ryscore.rate.RateSource;
import works.repka.ryscore.theme.Theme;
import works.repka.rysindex.content.SourceView;
import works.repka.rysindex.model.Category;
import works.repka.rysindex.model.FluidRes;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.ItemRes;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.model.Stack;
import works.repka.rysindex.runtime.CraftTree.Node;

/** Какой рецепт дерево и калькулятор темпа берут сами: самородки, блоки, переплавка инструментов. */
class CraftTreeChoiceTest {
    private static final Category CRAFTING = category("minecraft:crafting"), SMELTING = category("minecraft:smelting"),
        WASHING = category("create:splashing"), MILL = category("rysmachines:machine/eod/ore_mill"),
        DRAINING = category("create:draining"), FILLING = category("create:spout_filling"), MOBS = category("rysindex:mob_drops");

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
        tag(tags, "minecraft:logs", Items.ACACIA_LOG, Items.BIRCH_LOG, Items.OAK_LOG, Items.STRIPPED_ACACIA_LOG, Items.STRIPPED_OAK_LOG);
        tag(tags, "minecraft:planks", Items.ACACIA_PLANKS, Items.BIRCH_PLANKS, Items.OAK_PLANKS);
        BuiltInRegistries.ITEM.bindTags(tags);
        SMELTING.stations.add(new ItemRes(new ItemStack(Items.FURNACE)));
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

    /** Обход известной части съел весь срок: за вызов всё равно находится один новый ресурс, и счёт заканчивается (24.12). */
    @Test
    void slowTreeStillFinishes() {
        smeltRaw();
        CraftTree tree = new CraftTree(new ItemRes(new ItemStack(Items.LANTERN)), world, -1);
        int known = -1;
        for (int call = 0; call < 100 && !tree.ready(); call++) {
            tree.recompute();
            assertTrue(tree.ready() || tree.examined() > known, "вызов " + call + " ничего не нашёл");
            known = tree.examined();
        }
        assertTrue(tree.ready());
        assertRecipe("minecraft:iron_nugget", child(tree.root, Items.IRON_NUGGET));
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
        // блок складывают из слитков, а слиток дальше по кругу не идёт
        Node block = tree(Items.IRON_BLOCK).root;
        assertRecipe("minecraft:iron_block", block);
        assertNull(child(block, Items.IRON_INGOT).chosen());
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

    // ---- путь новичка (0.3.25): добытое в мире, тара, попутные выходы, непостроенные машины ----

    private final Item potash = Items.BONE_MEAL, ash = Items.GUNPOWDER;
    /** Жидкость, которой в мире нет: раскалённый теплоноситель. */
    private final Fluid coolant = Fluids.FLOWING_LAVA;

    private void mined(Item item, String... blocks) {
        world.nature.put(item, List.of(blocks));
    }

    private void zombieDrops(Item item) {
        world.drops.put(item, new SourceView(ResourceLocation.parse("minecraft:entities/zombie"), null, false, Component.literal("Зомби"),
            List.of(new SourceView.Drop(new ItemRes(new ItemStack(item)), 1, 1, 0.01f, null))));
    }

    /** Андезит из диорита, диорит из кварца: камень добывают, а не собирают, даже если рецепт свой и булыжник на руках. */
    @Test
    void andesiteIsMined() {
        craft("minecraft:andesite", Items.ANDESITE, 2, Items.DIORITE, Items.COBBLESTONE);
        craft("minecraft:diorite", Items.DIORITE, 2, Items.COBBLESTONE, Items.QUARTZ);
        craft("create:andesite_alloy", Items.BRICK, 1, Items.ANDESITE, Items.IRON_NUGGET);
        // пока о мире ничего не известно, путь прежний
        assertRecipe("minecraft:andesite", child(tree(Items.BRICK).root, Items.ANDESITE));
        mined(Items.ANDESITE);
        mined(Items.DIORITE);
        mined(Items.COBBLESTONE, "Камень");
        world.have.put(Items.COBBLESTONE, 64);
        for (boolean shortest : new boolean[] {false, true}) {
            CraftTree tree = tree(Items.BRICK);
            if (shortest) tree.setShortest(true);
            assertNull(child(tree.root, Items.ANDESITE).chosen());
            assertEquals("", child(tree.root, Items.ANDESITE).sources);
        }
        // сам андезит как цель по-прежнему раскрывается
        assertRecipe("minecraft:andesite", tree(Items.ANDESITE).root);
    }

    /** Кварц выпадает из руды: ни своя плавка руды, ни трофейная кузня III ему не нужны. */
    @Test
    void quartzIsMinedAndAnUnbuiltMachineComesLast() {
        BuildsForTest.with("eod:ore_mill", 3);
        world.add(new Recipe("minecraft:quartz_breath", MILL, 100, Items.QUARTZ, 1, List.of(any(Items.GRAVEL)), 3));
        smelt("othermod:quartz_from_ore", Items.QUARTZ, Items.NETHER_QUARTZ_ORE);
        craft("minecraft:comparator", Items.COMPARATOR, 1, Items.QUARTZ, Items.STONE);
        // даже без данных о мире чужая плавка в печи ближе, чем своя машина III, которую ещё строить
        assertRecipe("othermod:quartz_from_ore", child(tree(Items.COMPARATOR).root, Items.QUARTZ));
        mined(Items.QUARTZ, "Незерская кварцевая руда");
        Node quartz = child(tree(Items.COMPARATOR).root, Items.QUARTZ);
        assertNull(quartz.chosen());
        assertEquals("Незерская кварцевая руда", quartz.sources);
    }

    @Test
    void lowerStageComesFirst() {
        world.recipes.clear();
        BuildsForTest.with("eod:ore_mill", 3);
        for (int stage : new int[] {3, 1, 2}) {
            world.add(new Recipe("eod:silicon_" + stage, MILL, 100, Items.IRON_INGOT, 1, List.of(any(Items.RAW_IRON)), stage));
        }
        Node node = tree(Items.IRON_INGOT).root;
        assertRecipe("eod:silicon_1", node);
        assertEquals(1, node.toBuild.stage());
    }

    /** Поташ: промывка своя и простая, зола только попутная, её путь сам не раскрывается. */
    @Test
    void potashComesFromWashingAndAshIsAByProduct() {
        BuildsForTest.with("eod:ore_mill", 3);
        world.states.put(WASHING, Stations.State.MISSING);
        world.add(new Recipe("eod:leacher/warm", MILL, List.of(item(potash), item(Items.CLAY_BALL)),
            List.of(any(ash), Ing.of(new FluidRes(coolant, 4000))), 1));
        world.add(new Recipe("minecraft:potash_splashing", WASHING, 100, potash, 1, List.of(any(ash))));
        world.add(new Recipe("minecraft:heat_loop", MILL, List.of(new FluidRes(coolant, 18000), item(ash)),
            List.of(any(Items.COAL), Ing.of(new FluidRes(coolant, 18000))), 1));
        Node root = tree(potash).root;
        assertRecipe("minecraft:potash_splashing", root);
        Node ashNode = child(root, ash);
        assertNull(ashNode.chosen());
        assertFalse(ashNode.sources.isEmpty(), "пометка «попутно»");
        assertTrue(ashNode.options.get(0).side);
        // сам попутный предмет как цель показывает свою машину
        assertRecipe("minecraft:heat_loop", tree(ash).root);
        // глина из выщелачивателя тоже попутная
        craft("minecraft:bricks", Items.BRICKS, 1, Items.CLAY_BALL);
        assertNull(child(tree(Items.BRICKS).root, Items.CLAY_BALL).chosen());
    }

    /** В сборке слиток собирают из криц чужим рецептом: он всё равно раньше зомби. Нить остаётся с паука. */
    @Test
    void ironIngotIsSmeltedNotDroppedByZombies() {
        world.recipes.removeIf(r -> r.id.toString().equals("minecraft:iron_nugget_from_smelting"));
        zombieDrops(Items.IRON_INGOT);
        zombieDrops(Items.STRING);
        craft("kubejs:minecraft/iron_ingot", Items.IRON_INGOT, 1, Items.CLAY_BALL, Items.CLAY_BALL);
        smelt("minecraft:bloom_from_concentrate", Items.CLAY_BALL, Items.GRAVEL);
        smelt("othermod:bloom_from_raw_iron", Items.CLAY_BALL, Items.RAW_IRON);
        craft("othermod:string", Items.STRING, 1, Items.WHITE_WOOL);
        craft("minecraft:bow", Items.BOW, 1, Items.STICK, Items.STRING, Items.IRON_INGOT);
        mined(Items.RAW_IRON, "Железная руда");
        for (boolean shortest : new boolean[] {false, true}) {
            CraftTree tree = tree(Items.BOW);
            if (shortest) tree.setShortest(true);
            Node ingot = child(tree.root, Items.IRON_INGOT);
            assertRecipe("kubejs:minecraft/iron_ingot", ingot);
            assertNull(child(tree.root, Items.STRING).chosen());
            // плавка добытого раньше своего рецепта из концентрата
            if (!shortest) assertRecipe("othermod:bloom_from_raw_iron", child(ingot, Items.CLAY_BALL));
        }
        assertNull(child(child(tree(Items.IRON_INGOT).root, Items.CLAY_BALL), Items.RAW_IRON).chosen());
    }

    /** Жидкость из ведра и из творческого бака не добывается; пустое ведро не делают из полного. */
    @Test
    void containersAreNotASourceOfFluid() {
        world.tanks.put(Items.LAVA_BUCKET, coolant);
        world.tanks.put(Items.HONEY_BLOCK, coolant);
        world.add(new Recipe("create:empty_creative_tank", DRAINING, List.of(new FluidRes(coolant, 1000), item(Items.HONEY_BLOCK)),
            List.of(any(Items.HONEY_BLOCK)), 0));
        world.add(new Recipe("create:empty_bucket", DRAINING, List.of(new FluidRes(coolant, 1000), item(Items.BUCKET)), List.of(any(Items.LAVA_BUCKET)), 0));
        world.add(new Recipe("minecraft:casting", WASHING, List.of(item(Items.GOLD_BLOCK)), List.of(Ing.of(new FluidRes(coolant, 90))), 0));
        Node fluid = child(tree(Items.GOLD_BLOCK).root, coolant);
        assertEquals(2, fluid.options.size());
        assertNull(fluid.chosen());
        assertTrue(CraftTree.pours(world, new FluidRes(coolant, 1), world.recipe("create:empty_bucket")));
        assertFalse(CraftTree.pours(world, item(Items.BUCKET), world.recipe("create:empty_bucket")));
        CraftTree shortest = tree(Items.GOLD_BLOCK);
        shortest.setShortest(true);
        assertNull(child(shortest.root, coolant).chosen());
        assertNull(tree(Items.BUCKET).root.chosen());
        // настоящий способ берётся, даже если станция дальше
        world.add(new Recipe("eod:melting", SMELTING, List.of(new FluidRes(coolant, 90)), List.of(any(Items.IRON_INGOT)), 0));
        fluid = child(tree(Items.GOLD_BLOCK).root, coolant);
        assertRecipe("eod:melting", fluid);
        assertFalse(CraftTree.pours(world, new FluidRes(coolant, 1), world.recipe("eod:melting")));
        // настоящие способы стоят раньше слива, даже если их категория дальше
        world.states.put(MILL, Stations.State.MISSING);
        world.add(new Recipe("eod:late", MILL, List.of(new FluidRes(coolant, 90)), List.of(any(Items.BRICK)), 0));
        assertEquals(List.of("eod:melting", "eod:late", "create:empty_creative_tank", "create:empty_bucket"),
            child(tree(Items.GOLD_BLOCK).root, coolant).options.stream().map(o -> o.recipe.id().toString()).toList());
        // мёд из бутылки: бака у бутылки нет, её выдаёт оставшаяся пустая
        world.add(new Recipe("create:honey", DRAINING, List.of(new FluidRes(Fluids.FLOWING_WATER, 250), item(Items.GLASS_BOTTLE)),
            List.of(any(Items.HONEY_BOTTLE)), 0));
        world.add(new Recipe("create:candy", WASHING, List.of(item(Items.SUGAR)), List.of(Ing.of(new FluidRes(Fluids.FLOWING_WATER, 250))), 0));
        assertNull(child(tree(Items.SUGAR).root, Fluids.FLOWING_WATER).chosen());
    }

    /** Полное ведро наполняют, вода и лава из мира. */
    @Test
    void filledBucketIsFilledAndWaterIsRaw() {
        world.tanks.put(Items.LAVA_BUCKET, Fluids.LAVA);
        world.add(new Recipe("create:fill_lava_bucket", FILLING, List.of(item(Items.LAVA_BUCKET)),
            List.of(any(Items.BUCKET), Ing.of(new FluidRes(Fluids.LAVA, 1000))), 0));
        world.add(new Recipe("eod:lava", WASHING, List.of(new FluidRes(Fluids.LAVA, 100)), List.of(any(Items.COBBLESTONE)), 0));
        world.add(new Recipe("eod:water", WASHING, List.of(new FluidRes(Fluids.WATER, 100)), List.of(any(Items.SNOWBALL)), 0));
        world.add(new Recipe("minecraft:obsidian", WASHING, List.of(item(Items.OBSIDIAN)),
            List.of(any(Items.LAVA_BUCKET), Ing.of(new FluidRes(Fluids.WATER, 1000))), 0));
        Node root = tree(Items.OBSIDIAN).root;
        assertRecipe("minecraft:obsidian", root);
        assertNull(child(root, Fluids.WATER).chosen());
        Node bucket = child(root, Items.LAVA_BUCKET);
        assertRecipe("create:fill_lava_bucket", bucket);
        assertNull(child(bucket, Fluids.LAVA).chosen());
    }

    /** Плавка слитка в жидкий металл и литьё обратно это не перелив: слиток не тара. */
    @Test
    void meltingAnIngotIsNotAContainer() {
        smeltRaw();
        world.add(new Recipe("othermod:melt_ingot", SMELTING, List.of(new FluidRes(coolant, 90)), List.of(any(Items.IRON_INGOT)), 0));
        world.add(new Recipe("othermod:cast_ingot", WASHING, List.of(item(Items.IRON_INGOT)), List.of(Ing.of(new FluidRes(coolant, 90)), any(Items.BRICK)), 0));
        world.add(new Recipe("minecraft:casting", WASHING, List.of(item(Items.ANVIL)), List.of(Ing.of(new FluidRes(coolant, 90))), 0));
        Node fluid = child(tree(Items.ANVIL).root, coolant);
        assertRecipe("othermod:melt_ingot", fluid);
        assertRecipe("minecraft:iron_ingot_from_smelting_raw_iron", child(fluid, Items.IRON_INGOT));
    }

    @Test
    void creativeItemsAreNotIngredients() {
        world.recipes.clear();
        world.add(new Recipe("minecraft:gift", WASHING, 100, Items.DIAMOND, 1, List.of(any(Items.COMMAND_BLOCK))));
        assertNull(tree(Items.DIAMOND).root.chosen());
        world.states.put(WASHING, Stations.State.OWNED);
        world.states.put(MILL, Stations.State.MISSING);
        world.add(new Recipe("eod:pressing", MILL, 100, Items.DIAMOND, 1, List.of(any(Items.COAL))));
        assertRecipe("eod:pressing", tree(Items.DIAMOND).root);
    }

    /** Одинаковые пластины сведены к одной: берётся та, у которой рецепт есть, а не первая в теге. */
    @Test
    void interchangeableInputIsTheOneWithARecipe() {
        smeltRaw();
        craft("minecraft:golden_sheet", Items.GOLD_INGOT, 1, Items.IRON_INGOT);
        world.add(new Recipe("minecraft:clock", CRAFTING, 0, Items.CLOCK, 1, List.of(any(Items.COPPER_INGOT, Items.GOLD_INGOT), any(Items.REDSTONE))));
        assertRecipe("minecraft:golden_sheet", child(tree(Items.CLOCK).root, Items.GOLD_INGOT));
        world.have.put(Items.COPPER_INGOT, 1);
        assertTrue(child(tree(Items.CLOCK).root, Items.COPPER_INGOT).satisfied());
    }

    /** Девять самородков в слиток это сборка обратно, даже если слиток на самородки в этой сборке не делится. */
    @Test
    void ingotIsNotPackedFromNuggets() {
        world.recipes.clear();
        craft("othermod:gold_ingot_from_nugget", Items.GOLD_INGOT, 1, repeat(Items.GOLD_NUGGET, 9));
        smelt("minecraft:gold_ingot_from_smelting_raw_gold", Items.GOLD_INGOT, Items.RAW_GOLD);
        assertRecipe("minecraft:gold_ingot_from_smelting_raw_gold", tree(Items.GOLD_INGOT).root);
        // самородок добывается сам, а слиток иначе не сделать: складываем
        world.recipes.removeIf(r -> r.category == SMELTING);
        assertNull(tree(Items.GOLD_INGOT).root.chosen());
        smelt("othermod:nugget_from_gravel", Items.GOLD_NUGGET, Items.GRAVEL);
        assertRecipe("othermod:gold_ingot_from_nugget", tree(Items.GOLD_INGOT).root);
    }

    /** Камень из булыжника, хотя камень дробят обратно: булыжник добывают, круга нет. Топор на все брёвна один. */
    @Test
    void stoneIsSmeltedFromMinedCobblestoneAndOneAxeIsEnough() {
        smelt("minecraft:stone", Items.STONE, Items.COBBLESTONE);
        world.add(new Recipe("othermod:crush_stone", WASHING, 100, Items.COBBLESTONE, 1, List.of(any(Items.STONE))));
        craft("minecraft:stone_bricks", Items.STONE_BRICKS, 1, Items.STONE);
        assertNull(child(tree(Items.STONE_BRICKS).root, Items.STONE).chosen());
        mined(Items.COBBLESTONE, "Камень");
        assertRecipe("minecraft:stone", child(tree(Items.STONE_BRICKS).root, Items.STONE));

        craft("minecraft:stripped_oak_log", Items.STRIPPED_OAK_LOG, 1, Items.OAK_LOG, Items.IRON_AXE);
        CraftTree tree = tree(Items.STRIPPED_OAK_LOG);
        tree.setAmount(4);
        assertEquals(1, child(tree.root, Items.IRON_AXE).needed);
        assertEquals(4, child(tree.root, Items.OAK_LOG).needed);
    }

    /** Слиток из пыли, пыль из слитка: круг, даже если дробилка берёт слитки нескольких модов, а делается один. */
    @Test
    void dustOfTheSameIngotIsACircle() {
        world.recipes.clear();
        world.add(new Recipe("minecraft:ingot_from_dust", SMELTING, 200, Items.IRON_INGOT, 1, List.of(any(Items.WHITE_DYE, Items.GRAY_DYE))));
        world.add(new Recipe("othermod:crush_ingot", WASHING, 100, Items.GRAY_DYE, 1, List.of(any(Items.NETHERITE_INGOT, Items.IRON_INGOT))));
        world.states.put(WASHING, Stations.State.MISSING);
        world.add(new Recipe("othermod:alloy", WASHING, 100, Items.IRON_INGOT, 1, List.of(any(Items.COAL), any(Items.RAW_IRON))));
        assertRecipe("othermod:alloy", tree(Items.IRON_INGOT).root);
        // пыль на руках это уже не круг
        world.have.put(Items.GRAY_DYE, 1);
        assertRecipe("minecraft:ingot_from_dust", tree(Items.IRON_INGOT).root);
    }

    /** Рецепт самой сборки не уступает рецепту чужого мода из-за порядка категорий. */
    @Test
    void packRecipeIsAsGoodAsTheModsOwn() {
        world.recipes.clear();
        world.states.put(SMELTING, Stations.State.OWNED);
        smelt("othermod:clay", Items.CLAY_BALL, Items.SUGAR);
        world.add(new Recipe("kubejs:clay", WASHING, 100, Items.CLAY_BALL, 1, List.of(any(Items.WHEAT))));
        assertRecipe("kubejs:clay", tree(Items.CLAY_BALL).root);
    }

    /** «Темп» берёт из дерева вариант, а сколько его нужно, говорит рецепт: 1800 мБ на отливку, а не 1. */
    @Test
    void rateKeepsTheAmountOfTheRecipe() {
        Ing ing = Ing.of(new FluidRes(coolant, 1800));
        assertEquals(1800, RateCalc.perCraft(ing, new FluidRes(coolant, 1)).amount);
        assertEquals(1800, RateCalc.perCraft(ing, null).amount);
    }

    // ---- 0.3.26: числа потока, запас самого предмета, станция при полных руках, что не тратится ----

    private static RateSource.Flow flow(Item item, double perMinute) {
        return RateSource.Flow.item(new ItemStack(item), perMinute);
    }

    /** Выщелачиватель: карточка потока показывает одну золу и минутный объём воды, а машина берёт 8 золы и 1000 мБ на 4 поташа. */
    @Test
    void flowTakesWhatTheRateSays() {
        world.recipes.clear();
        world.states.put(MILL, Stations.State.OWNED);
        ResourceLocation boost = ResourceLocation.parse("eod:soap");
        Recipe leach = new Recipe("eod:leacher/cold", MILL, List.of(item(potash), item(Items.CLAY_BALL)),
            List.of(any(ash), Ing.of(new FluidRes(Fluids.WATER, 4000)), any(Items.HONEYCOMB), any(Items.DIAMOND)), 0);
        leach.rate = new RateSource() {
            @Override
            public ResourceLocation rateId() {
                return leach.id;
            }

            @Override
            public List<Boost> rateBoosts() {
                return List.of(Boost.builder(boost).build());
            }

            @Override
            public Result rateAt(Setup setup) {
                Result.Builder b = Result.builder().in(flow(ash, 32)).in(Flow.fluid(Fluids.WATER, 4000)).out(flow(potash, 16)).out(flow(Items.CLAY_BALL, 4));
                if (setup.boost(boost)) b.in(flow(Items.HONEYCOMB, 2).asBoost());
                return b.build();
            }
        };
        world.add(leach);
        CraftTree tree = tree(potash);
        tree.setAmount(4);
        assertRecipe("eod:leacher/cold", tree.root);
        assertEquals(8, child(tree.root, ash).needed);
        assertEquals(1000, child(tree.root, Fluids.WATER).needed);
        // присадка не нужна, катализатор нужен один
        assertEquals(3, tree.root.children.size());
        assertEquals(1, child(tree.root, Items.DIAMOND).needed);
        assertEquals(3, Supply.needed(leach).size());
        tree.setAmount(5);
        assertEquals(10, child(tree.root, ash).needed);
        assertEquals(1250, child(tree.root, Fluids.WATER).needed);
    }

    private Recipe powered(String id, Item out, double rotation, RateSource.Flow... in) {
        Recipe r = new Recipe(id, MILL, 0, out, 8, List.of());
        r.rate = new RateSource() {
            @Override
            public ResourceLocation rateId() {
                return r.id;
            }

            @Override
            public Result rateAt(Setup setup) {
                Result.Builder b = Result.builder().rotation(rotation).out(flow(out, 8));
                for (Flow f : in) b.in(f);
                return b.build();
            }
        };
        world.add(r);
        return r;
    }

    /** Окалина у Маховика: предметов машина не берёт, только вращение. Это рецепт, а не сырьё (0.3.35). */
    @Test
    void machineThatOnlyNeedsRotationIsAWay() {
        world.recipes.clear();
        world.states.put(MILL, Stations.State.OWNED);
        powered("eod:organ/kora", Items.CLAY_BALL, 16000);
        craft("eod:vitriol", Items.BRICK, 1, Items.CLAY_BALL);
        CraftTree tree = tree(Items.BRICK);
        Node scale = child(tree.root, Items.CLAY_BALL);
        assertRecipe("eod:organ/kora", scale);
        assertTrue(scale.chosen().usual());
        assertTrue(scale.chosen().poweredOnly());
        assertEquals(16000, scale.chosen().rotation());
        assertTrue(tree.raw.isEmpty());
        assertTrue(tree.powered);
        assertRecipe("eod:organ/kora", tree(Items.CLAY_BALL).root);
        CraftTree shortest = tree(Items.BRICK);
        shortest.setShortest(true);
        assertRecipe("eod:organ/kora", child(shortest.root, Items.CLAY_BALL));
    }

    /** Цель на мане (Семя сада) остаётся рецептом, цикл совсем без входов (обломок) скрыт. */
    @Test
    void machineMustTakeSomething() {
        world.recipes.clear();
        world.states.put(MILL, Stations.State.OWNED);
        Recipe r = powered("eod:wreck_loop/last_cycle", Items.CLAY_BALL, 0);
        assertTrue(tree(Items.CLAY_BALL).root.options.isEmpty());
        r.unseen = true;
        assertRecipe("eod:wreck_loop/last_cycle", tree(Items.CLAY_BALL).root);
    }

    /** Бесплатный рецепт чужого мода, вход, о котором карточка молчит, и машина, что делает другое: как и раньше, не способ. */
    @Test
    void freeRecipesStayHidden() {
        world.recipes.clear();
        world.states.put(MILL, Stations.State.OWNED);
        world.add(new Recipe("othermod:free", MILL, 0, Items.CLAY_BALL, 1, List.of()));
        assertNull(tree(Items.CLAY_BALL).root.chosen());
        assertTrue(tree(Items.CLAY_BALL).root.options.isEmpty());
        powered("eod:hidden_input", Items.CLAY_BALL, 100, flow(Items.DIAMOND, 1));
        assertTrue(tree(Items.CLAY_BALL).root.options.isEmpty());
        assertFalse(tree(Items.CLAY_BALL).powered);
        // добытое в мире остаётся сырьём, даже если машина умеет делать его из вращения
        powered("eod:clay", Items.CLAY_BALL, 100);
        world.nature.put(Items.CLAY_BALL, List.of());
        craft("eod:brick", Items.BRICK, 1, Items.CLAY_BALL);
        assertNull(child(tree(Items.BRICK).root, Items.CLAY_BALL).chosen());
    }

    /** Поток из одних жидкостей: карточка и темп совпадают, но это минута работы, а не партия, которую берут целиком. */
    @Test
    void liquidFlowIsNotABatch() {
        world.recipes.clear();
        world.states.put(MILL, Stations.State.OWNED);
        Recipe cool = new Recipe("eod:turbine/chain", MILL, List.of(new FluidRes(Fluids.LAVA, 30000)),
            List.of(Ing.of(new FluidRes(Fluids.WATER, 30000))), 0);
        cool.rate = new RateSource() {
            @Override
            public ResourceLocation rateId() {
                return cool.id;
            }

            @Override
            public Result rateAt(Setup setup) {
                return Result.builder().in(Flow.fluid(Fluids.WATER, 30000)).out(Flow.fluid(Fluids.LAVA, 30000)).build();
            }
        };
        world.nature.remove(Fluids.LAVA);
        world.add(cool);
        CraftTree tree = new CraftTree(new FluidRes(Fluids.LAVA, 1), world);
        tree.setAmount(4500);
        assertEquals(4500, child(tree.root, Fluids.WATER).needed);
    }

    /** Цикл: карточка показывает партию целиком, и лишнее от партии остаётся. */
    @Test
    void batchKeepsTheNumbersOfTheCard() {
        world.recipes.clear();
        world.states.put(MILL, Stations.State.OWNED);
        Recipe batch = new Recipe("eod:batch", MILL, 0, Items.BRICK, 4, List.of(new Ing(List.of(new ItemRes(new ItemStack(Items.CLAY_BALL, 6))), null)));
        batch.rate = new RateSource() {
            @Override
            public ResourceLocation rateId() {
                return batch.id;
            }

            @Override
            public Result rateAt(Setup setup) {
                return Result.builder().in(flow(Items.CLAY_BALL, 9)).out(flow(Items.BRICK, 6)).build();
            }
        };
        world.add(batch);
        CraftTree tree = tree(Items.BRICK);
        tree.setAmount(5);
        assertEquals(2, tree.root.crafts);
        assertEquals(12, child(tree.root, Items.CLAY_BALL).needed);
    }

    /** Слиток из пыли, пыль из слитка: слиток в рюкзаке не делает этот круг кратчайшим, и «сейчас» так не сделать. */
    @Test
    void ownStockIsNotAWayToTheItem() {
        world.recipes.clear();
        smelt("minecraft:ingot_from_dust", Items.IRON_INGOT, Items.GRAY_DYE);
        world.add(new Recipe("othermod:crush_ingot", WASHING, 100, Items.GRAY_DYE, 1, List.of(any(Items.NETHERITE_INGOT, Items.IRON_INGOT))));
        craft("minecraft:ingot_from_bloom", Items.IRON_INGOT, 1, Items.CLAY_BALL, Items.CLAY_BALL);
        smelt("minecraft:bloom", Items.CLAY_BALL, Items.RAW_IRON);
        world.have.put(Items.IRON_INGOT, 1);
        for (boolean shortest : new boolean[] {false, true}) {
            CraftTree tree = tree(Items.IRON_INGOT);
            if (shortest) tree.setShortest(true);
            assertRecipe("minecraft:ingot_from_bloom", tree.root);
            tree.setAmount(9);
            tree.choose(tree.root, world.recipe("minecraft:ingot_from_dust"));
            Node dust = child(tree.root, Items.GRAY_DYE);
            for (Node c : dust.children) assertFalse(c.satisfied(), "запас самого слитка");
            assertFalse(tree.raw.isEmpty());
        }
    }

    /** Стержень: прокатный стан чужой, пресс свой, станций нет обеих, слиток в рюкзаке, формы нет. */
    @Test
    void everythingInHandBeatsTheOwnRecipe() {
        world.recipes.clear();
        for (Category c : List.of(WASHING, MILL)) world.states.put(c, Stations.State.MISSING);
        world.add(new Recipe("othermod:rolling", WASHING, 0, Items.LIGHTNING_ROD, 2, List.of(any(Items.IRON_INGOT))));
        world.add(new Recipe("minecraft:press", MILL, 0, Items.LIGHTNING_ROD, 2, List.of(any(Items.IRON_INGOT), mold())));
        // форма добывается: свой рецепт первый, а со слитком в рюкзаке ближе чужой
        world.nature.put(Items.FLOWER_BANNER_PATTERN, List.of());
        assertRecipe("minecraft:press", tree(Items.LIGHTNING_ROD).root);
        world.have.put(Items.IRON_INGOT, 1);
        assertRecipe("othermod:rolling", tree(Items.LIGHTNING_ROD).root);
        // форму ещё делать: чужой рецепт без неё ближе и без слитка
        world.nature.remove(Items.FLOWER_BANNER_PATTERN);
        craft("minecraft:mold", Items.FLOWER_BANNER_PATTERN, 1, Items.PAPER);
        assertRecipe("othermod:rolling", tree(Items.LIGHTNING_ROD).root);
        world.have.clear();
        assertRecipe("othermod:rolling", tree(Items.LIGHTNING_ROD).root);
        world.have.put(Items.IRON_INGOT, 1);
        // форма тоже есть: свой рецепт снова первый
        world.have.put(Items.FLOWER_BANNER_PATTERN, 1);
        assertRecipe("minecraft:press", tree(Items.LIGHTNING_ROD).root);
    }

    private static Ing mold() {
        return Ing.kept(List.of(item(Items.FLOWER_BANNER_PATTERN)), null);
    }

    /** Форма нужна одна на весь заказ и на все ветки. */
    @Test
    void oneMoldForTheWholeOrder() {
        world.recipes.clear();
        world.add(new Recipe("minecraft:press_rod", WASHING, 0, Items.LIGHTNING_ROD, 1, List.of(any(Items.COPPER_INGOT), mold())));
        world.add(new Recipe("minecraft:press_bar", WASHING, 0, Items.IRON_BARS, 1, List.of(any(Items.IRON_INGOT), mold())));
        craft("minecraft:mold", Items.FLOWER_BANNER_PATTERN, 1, Items.PAPER);
        craft("minecraft:cage", Items.LANTERN, 1, Items.LIGHTNING_ROD, Items.IRON_BARS);
        CraftTree tree = tree(Items.LANTERN);
        tree.setAmount(16);
        assertEquals(1, child(child(tree.root, Items.LIGHTNING_ROD), Items.FLOWER_BANNER_PATTERN).needed);
        assertEquals(16, child(child(tree.root, Items.LIGHTNING_ROD), Items.COPPER_INGOT).needed);
        assertEquals(1, tree.raw.get(Items.PAPER).need);
        assertEquals(0, child(child(tree.root, Items.IRON_BARS), Items.FLOWER_BANNER_PATTERN).remaining());
        // «Темп» форму в поток не пишет: её узнаёт то же правило
        CraftTree.Option option = child(tree.root, Items.LIGHTNING_ROD).chosen();
        for (Takes.Take take : option.takes.list) {
            assertEquals(take.ing().kept, tree.kept(child(tree.root, Items.LIGHTNING_ROD), option, take, take.ing().options.get(0)));
        }
    }

    /** Имя машины из блоков это название категории, а не «Контроллер: …». */
    @Test
    void machineNameHasNoController() {
        ingotWays(1);
        BuildsForTest.with("eod:ore_mill", 3).build("eod:ore_mill", 1);
        Node node = tree(Items.IRON_INGOT).root;
        RateCalc.Info info = new RateCalc.Info(node.stack.key(), node.stack);
        info.option = node.chosen();
        info.source = info.option.recipe.rateSource();
        assertEquals(MILL.title.getString(), RateCalc.machineName(info));
    }

    // ---- 0.3.29: порода дерева и кожа из шкурок ----

    /** Корпус Create: любое обтёсанное бревно, и первой в теге стоит акация. */
    @Test
    void oakIsTheDefaultWood() {
        for (String wood : new String[] {"acacia", "birch", "oak"}) {
            Item log = BuiltInRegistries.ITEM.get(ResourceLocation.parse(wood + "_log"));
            craft("minecraft:" + wood + "_planks", BuiltInRegistries.ITEM.get(ResourceLocation.parse(wood + "_planks")), 4, log);
            mined(log);
        }
        craft("minecraft:stripped_acacia_log", Items.STRIPPED_ACACIA_LOG, 1, Items.ACACIA_LOG);
        craft("minecraft:stripped_oak_log", Items.STRIPPED_OAK_LOG, 1, Items.OAK_LOG);
        world.add(new Recipe("minecraft:casing", CRAFTING, 0, Items.BRICK, 1, List.of(any(Items.STRIPPED_ACACIA_LOG, Items.STRIPPED_OAK_LOG), any(Items.CLAY_BALL))));
        world.add(new Recipe("minecraft:barrel", CRAFTING, 0, Items.BARREL, 1, List.of(any(Items.ACACIA_PLANKS, Items.BIRCH_PLANKS, Items.OAK_PLANKS))));
        world.add(new Recipe("minecraft:charcoal", SMELTING, 200, Items.CHARCOAL, 1, List.of(any(Items.ACACIA_LOG, Items.BIRCH_LOG, Items.OAK_LOG))));
        child(tree(Items.BRICK).root, Items.STRIPPED_OAK_LOG);
        child(tree(Items.BARREL).root, Items.OAK_PLANKS);
        child(tree(Items.CHARCOAL).root, Items.OAK_LOG);
        // своя порода раньше дуба: доски, бревно под доски, бревно под обтёсанное
        world.have.put(Items.BIRCH_PLANKS, 1);
        assertTrue(child(tree(Items.BARREL).root, Items.BIRCH_PLANKS).satisfied());
        world.have.clear();
        world.have.put(Items.BIRCH_LOG, 1);
        assertTrue(child(child(tree(Items.BARREL).root, Items.BIRCH_PLANKS), Items.BIRCH_LOG).satisfied());
        // берёзы среди обтёсанных нет
        child(tree(Items.BRICK).root, Items.STRIPPED_OAK_LOG);
        world.have.put(Items.ACACIA_LOG, 1);
        assertTrue(child(child(tree(Items.BRICK).root, Items.STRIPPED_ACACIA_LOG), Items.ACACIA_LOG).satisfied());
        // и дуб тоже есть: дуб
        world.have.put(Items.OAK_LOG, 1);
        assertTrue(child(child(tree(Items.BRICK).root, Items.STRIPPED_OAK_LOG), Items.OAK_LOG).satisfied());
        assertTrue(child(child(tree(Items.BARREL).root, Items.OAK_PLANKS), Items.OAK_LOG).satisfied());
    }

    /** Дуба среди вариантов нет или его негде взять: остаётся первая порода, а не дерево порядка не меняет. */
    @Test
    void woodRuleIsNarrow() {
        world.add(new Recipe("minecraft:barrel", CRAFTING, 0, Items.BARREL, 1, List.of(any(Items.ACACIA_LOG, Items.BIRCH_LOG))));
        world.add(new Recipe("minecraft:charcoal", SMELTING, 200, Items.CHARCOAL, 1, List.of(any(Items.ACACIA_LOG, Items.OAK_LOG))));
        world.add(new Recipe("minecraft:torch", CRAFTING, 0, Items.SOUL_TORCH, 1, List.of(any(Items.COAL, Items.OAK_LOG))));
        mined(Items.ACACIA_LOG);
        mined(Items.COAL);
        child(tree(Items.BARREL).root, Items.ACACIA_LOG);
        child(tree(Items.CHARCOAL).root, Items.ACACIA_LOG);
        mined(Items.OAK_LOG);
        child(tree(Items.SOUL_TORCH).root, Items.COAL);
        child(tree(Items.CHARCOAL).root, Items.OAK_LOG);
    }

    /** Кожа с коровы ближе, чем из четырёх кроличьих шкурок. */
    @Test
    void leatherComesFromCowsNotFromRabbitHides() {
        craft("minecraft:leather", Items.LEATHER, 1, repeat(Items.RABBIT_HIDE, 4));
        craft("minecraft:item_frame", Items.ITEM_FRAME, 1, Items.LEATHER);
        // пока о добыче ничего не известно, путь прежний
        assertRecipe("minecraft:leather", child(tree(Items.ITEM_FRAME).root, Items.LEATHER));
        zombieDrops(Items.RABBIT_HIDE);
        assertRecipe("minecraft:leather", child(tree(Items.ITEM_FRAME).root, Items.LEATHER));
        zombieDrops(Items.LEATHER);
        Node leather = child(tree(Items.ITEM_FRAME).root, Items.LEATHER);
        assertNull(leather.chosen());
        assertFalse(leather.sources.isEmpty());
        // сама кожа как цель, шкурки в рюкзаке, выбор игрока и рецепт по умолчанию главнее
        assertRecipe("minecraft:leather", tree(Items.LEATHER).root);
        world.have.put(Items.RABBIT_HIDE, 1);
        assertRecipe("minecraft:leather", child(tree(Items.ITEM_FRAME).root, Items.LEATHER));
        world.have.clear();
        CraftTree tree = tree(Items.ITEM_FRAME);
        tree.choose(child(tree.root, Items.LEATHER), world.recipe("minecraft:leather"));
        assertRecipe("minecraft:leather", child(tree.root, Items.LEATHER));
        world.preferred.put(Items.LEATHER, RecipeRef.of(CRAFTING, world.recipe("minecraft:leather")));
        assertRecipe("minecraft:leather", child(tree(Items.ITEM_FRAME).root, Items.LEATHER));
    }

    /** Костная мука выпадает из рыбы, но из кости её три; сырьё со своим рецептом и рецепт сборки правила не касаются. */
    @Test
    void lootRuleIsNarrow() {
        craft("minecraft:bone_meal", Items.BONE_MEAL, 3, Items.BONE);
        craft("minecraft:white_dye", Items.WHITE_DYE, 1, Items.BONE_MEAL);
        zombieDrops(Items.BONE);
        zombieDrops(Items.BONE_MEAL);
        assertRecipe("minecraft:bone_meal", child(tree(Items.WHITE_DYE).root, Items.BONE_MEAL));
        craft("minecraft:item_frame", Items.ITEM_FRAME, 1, Items.LEATHER);
        craft("kubejs:leather", Items.LEATHER, 1, repeat(Items.ROTTEN_FLESH, 4));
        craft("minecraft:leather", Items.LEATHER, 1, repeat(Items.RABBIT_HIDE, 4));
        for (Item i : List.of(Items.LEATHER, Items.ROTTEN_FLESH, Items.RABBIT_HIDE)) zombieDrops(i);
        assertRecipe("kubejs:leather", child(tree(Items.ITEM_FRAME).root, Items.LEATHER));
        world.recipes.remove(world.recipe("kubejs:leather"));
        craft("minecraft:rabbit_hide", Items.RABBIT_HIDE, 1, Items.STRING, Items.CLAY_BALL);
        assertRecipe("minecraft:leather", child(tree(Items.ITEM_FRAME).root, Items.LEATHER));
    }

    // ---- мир теста ----

    private static Stack item(Item item) {
        return new ItemRes(new ItemStack(item));
    }

    private CraftTree tree(Item target) {
        CraftTree tree = new CraftTree(new ItemRes(new ItemStack(target)), world);
        tree.recompute();
        return tree;
    }

    private static Node child(Node node, Object item) {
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
            SMELTING, Stations.State.MISSING, WASHING, Stations.State.OWNED, DRAINING, Stations.State.OWNED, FILLING, Stations.State.OWNED));
        /** Что добывается в мире и из какого блока выпадает. */
        final Map<Object, List<String>> nature = new HashMap<>(Map.of(Fluids.WATER, List.of(), Fluids.LAVA, List.of()));
        /** Что с мобов. */
        final Map<Item, SourceView> drops = new HashMap<>();
        /** Чем наполнен предмет. */
        final Map<Item, Fluid> tanks = new HashMap<>();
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
            for (Category c : List.of(CRAFTING, SMELTING, WASHING, DRAINING, FILLING, MILL)) groups.put(c, new ArrayList<>());
            for (Recipe r : recipes) if (r.outs.stream().anyMatch(o -> o.key().equals(stack.key()))) groups.get(r.category).add(r);
            for (var drop : drops.entrySet()) {
                if (drop.getKey() == stack.key()) groups.computeIfAbsent(MOBS, c -> new ArrayList<>()).add(drop.getValue());
            }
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
        List<String> nature(Stack stack) {
            return nature.get(stack.key());
        }

        @Override
        boolean holds(Stack container, Stack content) {
            return tanks.get(container.key()) == content.key();
        }

        @Override
        ItemStack remainder(Stack stack) {
            Item left = stack.item().getItem().getCraftingRemainingItem();
            return left == null ? ItemStack.EMPTY : new ItemStack(left);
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
        final List<Stack> outs;
        final List<Ing> in;
        /** Ступень машины, с которой процесс открыт; 0: темпа машина не отдаёт. */
        final int stage;
        RateSource rate;
        /** Берёт то, чего темп не называет: ману. */
        boolean unseen;

        @Override
        public boolean takesUnseen() {
            return unseen;
        }

        Recipe(String id, Category category, int ticks, Item out, int count, List<Ing> in) {
            this(id, category, ticks, out, count, in, 0);
        }

        Recipe(String id, Category category, int ticks, Item out, int count, List<Ing> in, int stage) {
            this.stage = stage;
            this.id = ResourceLocation.parse(id);
            this.category = category;
            this.ticks = ticks;
            this.outs = List.of(new ItemRes(new ItemStack(out, count)));
            this.in = in;
        }

        /** Несколько выходов, предметы и жидкости. */
        Recipe(String id, Category category, List<Stack> outs, List<Ing> in, int stage) {
            this.stage = stage;
            this.id = ResourceLocation.parse(id);
            this.category = category;
            this.ticks = 100;
            this.outs = outs;
            this.in = in;
        }

        @Override
        public RateSource rateSource() {
            return rate != null ? rate : stage == 0 ? null : BuildsForTest.rate(id, stage, 3);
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
            return outs;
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
