package works.repka.rysindex.neoforge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import works.repka.ryscore.builds.BuildView;
import works.repka.ryscore.builds.ClientBuilds;
import works.repka.ryscore.rate.RateSource;
import works.repka.ryscore.scene.StructurePreview;

/**
 * Поставщик построек для сценария {@code builds}: две машины с категориями JEI, названными как у RYSMachines
 * ({@code rysmachines:machine/<ns>/<путь>}), процессы со ступенями и постройки рецептами. Построенное меняет сам тест.
 * В других сценариях плагин ничего не добавляет, в боевой jar класс не входит.
 */
@JeiPlugin
public final class AutoTestBuilds implements IModPlugin {
    static final ResourceLocation MILL = ResourceLocation.parse("eod:ore_mill"), PRESS = ResourceLocation.parse("eod:bell_press");
    static final Fake FAKE = new Fake();
    private static final RecipeType<Build> STRUCTURE = RecipeType.create("rysmachines", "structure", Build.class);

    static boolean on() {
        return "builds".equals(System.getProperty("rysindex.autotest"));
    }

    static void register() {
        if (on()) ClientBuilds.register(FAKE);
    }

    record Machine(ResourceLocation id, String name, Item controller, int stages) {
        RecipeType<Process> type() {
            return RecipeType.create("rysmachines", "machine/" + id.getNamespace() + "/" + id.getPath(), Process.class);
        }
    }

    private static final List<Machine> MACHINES = List.of(new Machine(MILL, "Рудная мельница", Items.LODESTONE, 3),
        new Machine(PRESS, "Колокольный пресс", Items.BEACON, 1));

    private static Machine machine(ResourceLocation id) {
        return MACHINES.stream().filter(m -> m.id.equals(id)).findFirst().orElseThrow();
    }

    /** Поставщик: до {@link #present} о постройках не знает никто, как в сборке без RYSMachines. */
    static final class Fake implements BuildView {
        private boolean present;
        private final Map<ResourceLocation, Integer> built = new LinkedHashMap<>();

        void present(boolean value) {
            present = value;
            ClientBuilds.changed();
        }

        void build(ResourceLocation id, int stage) {
            built.put(id, stage);
            ClientBuilds.changed();
        }

        @Override
        public Collection<ResourceLocation> all() {
            return present ? MACHINES.stream().map(Machine::id).toList() : List.of();
        }

        @Override
        public Component name(ResourceLocation build) {
            return Component.literal(machine(build).name);
        }

        @Override
        public ItemStack icon(ResourceLocation build) {
            return new ItemStack(machine(build).controller);
        }

        @Override
        public int stages(ResourceLocation build) {
            return machine(build).stages;
        }

        @Override
        public StructurePreview preview(ResourceLocation build, int stage) {
            return new Build(machine(build), stage);
        }

        @Override
        public int builtStage(ResourceLocation build) {
            return built.getOrDefault(build, 0);
        }
    }

    /** Процесс машины: темп растёт со ступенью, до ступени {@code first} закрыт. */
    record Process(Machine machine, ResourceLocation id, List<ItemStack> in, ItemStack out, int first) implements RateSource {
        @Override
        public ResourceLocation rateId() {
            return id;
        }

        @Override
        public ItemStack rateMachine() {
            return new ItemStack(machine.controller);
        }

        @Override
        public List<Stage> rateStages() {
            List<Stage> list = new ArrayList<>();
            for (int s = 1; machine.stages > 1 && s <= machine.stages; s++) {
                list.add(Stage.builder(s).rate(s).locked(s < first ? Component.literal("Процесс открыт со ступени " + "I".repeat(first)) : null).build());
            }
            return list;
        }

        @Override
        public Result rateAt(Setup setup) {
            Result.Builder b = Result.builder().rate(setup.stage()).energy(40);
            for (ItemStack s : in) b.in(Flow.item(s, 20.0 * s.getCount() * setup.stage()));
            return b.out(Flow.item(out, 20.0 * out.getCount() * setup.stage())).build();
        }
    }

    /** Постройка ступени рецептом, как у RYSMachines. */
    record Build(Machine machine, int stage) implements StructurePreview {
        @Override
        public ResourceLocation previewId() {
            return ResourceLocation.fromNamespaceAndPath("rysmachines", "structure/" + machine.id.getPath() + "/" + stage);
        }

        @Override
        public Map<BlockPos, List<BlockState>> previewBlocks() {
            Map<BlockPos, List<BlockState>> map = new LinkedHashMap<>();
            for (int y = 0; y <= stage; y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
                boolean core = x == 1 && z == 2 && y == 1;
                map.put(new BlockPos(x, y, z), List.of(core ? Blocks.LODESTONE.defaultBlockState()
                    : y == 0 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : Blocks.COPPER_BLOCK.defaultBlockState()));
            }
            return map;
        }

        @Override
        public List<List<ItemStack>> previewMaterials() {
            return List.of(List.of(new ItemStack(Items.POLISHED_DEEPSLATE, 9)), List.of(new ItemStack(Items.COPPER_BLOCK, 9 * stage - 1)));
        }

        @Override
        public ItemStack previewResult() {
            return new ItemStack(machine.controller);
        }

        @Override
        public Component previewCaption() {
            return Component.literal("Ступень " + "I".repeat(stage));
        }
    }

    private static List<Process> processes(Machine m) {
        if (m.id.equals(PRESS)) return List.of(new Process(m, ResourceLocation.parse("eod:bell"),
            List.of(new ItemStack(Items.GOLD_INGOT, 5), new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.OAK_PLANKS, 4)), new ItemStack(Items.BELL), 1));
        return List.of(
            new Process(m, ResourceLocation.parse("eod:iron_ingot"), List.of(new ItemStack(Items.RAW_IRON)), new ItemStack(Items.IRON_INGOT, 2), 1),
            new Process(m, ResourceLocation.parse("eod:gold_ingot"), List.of(new ItemStack(Items.RAW_GOLD)), new ItemStack(Items.GOLD_INGOT, 2), 3));
    }

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("rysindex", "autotest_builds");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration r) {
        if (!on()) return;
        var gui = r.getJeiHelpers().getGuiHelper();
        for (Machine m : MACHINES) {
            IDrawable icon = gui.createDrawableItemStack(new ItemStack(m.controller));
            r.addRecipeCategories(new IRecipeCategory<Process>() {
                @Override
                public RecipeType<Process> getRecipeType() {
                    return m.type();
                }

                @Override
                public Component getTitle() {
                    return Component.literal(m.name);
                }

                @Override
                public IDrawable getIcon() {
                    return icon;
                }

                @Override
                public int getWidth() {
                    return 120;
                }

                @Override
                public int getHeight() {
                    return 24;
                }

                @Override
                public ResourceLocation getRegistryName(Process p) {
                    return p.id;
                }

                @Override
                public void setRecipe(IRecipeLayoutBuilder b, Process p, IFocusGroup f) {
                    int x = 2;
                    for (ItemStack s : p.in) {
                        b.addSlot(RecipeIngredientRole.INPUT, x, 4).setStandardSlotBackground().addItemStack(s);
                        x += 18;
                    }
                    b.addSlot(RecipeIngredientRole.OUTPUT, 98, 4).setStandardSlotBackground().addItemStack(p.out);
                }
            });
        }
        IDrawable icon = gui.createDrawableItemStack(new ItemStack(Items.LODESTONE));
        r.addRecipeCategories(new IRecipeCategory<Build>() {
            @Override
            public RecipeType<Build> getRecipeType() {
                return STRUCTURE;
            }

            @Override
            public Component getTitle() {
                return Component.literal("Постройка машин");
            }

            @Override
            public IDrawable getIcon() {
                return icon;
            }

            @Override
            public int getWidth() {
                return 176;
            }

            @Override
            public int getHeight() {
                return 120;
            }

            @Override
            public ResourceLocation getRegistryName(Build b) {
                return b.previewId();
            }

            @Override
            public void setRecipe(IRecipeLayoutBuilder b, Build v, IFocusGroup f) {
                b.addSlot(RecipeIngredientRole.OUTPUT, 80, 50).addItemStack(v.previewResult());
            }
        });
    }

    @Override
    public void registerRecipes(IRecipeRegistration r) {
        if (!on()) return;
        List<Build> builds = new ArrayList<>();
        for (Machine m : MACHINES) {
            r.addRecipes(m.type(), processes(m));
            for (int s = 1; s <= m.stages; s++) builds.add(new Build(m, s));
        }
        r.addRecipes(STRUCTURE, builds);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        if (!on()) return;
        for (Machine m : MACHINES) r.addRecipeCatalyst(new ItemStack(m.controller), m.type());
    }
}
