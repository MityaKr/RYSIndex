package works.repka.ryscore.builds;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import works.repka.ryscore.rate.RateSource;
import works.repka.ryscore.scene.StructurePreview;

/** Постройки для тестов RYSIndex. Лежит в пакете ядра: забыть поставщиков может только он ({@link ClientBuilds#reset}). */
public final class BuildsForTest {
    private BuildsForTest() {}

    public static void reset() {
        ClientBuilds.reset();
    }

    /** Поставщик с одной непостроенной постройкой. */
    public static Fake with(String build, int stages) {
        Fake fake = new Fake();
        fake.stages.put(ResourceLocation.parse(build), stages);
        ClientBuilds.register(fake);
        ClientBuilds.changed();
        return fake;
    }

    /** Темп машины, чей процесс открыт со ступени {@code first}. */
    public static RateSource rate(ResourceLocation id, int first, int count) {
        return new RateSource() {
            @Override
            public ResourceLocation rateId() {
                return id;
            }

            @Override
            public List<Stage> rateStages() {
                List<Stage> out = new java.util.ArrayList<>();
                for (int s = 1; s <= count; s++) out.add(Stage.builder(s).rate(s).locked(s < first ? Component.literal("locked") : null).build());
                return out;
            }

            @Override
            public Result rateAt(Setup setup) {
                return Result.builder().build();
            }
        };
    }

    public static final class Fake implements BuildView {
        final Map<ResourceLocation, Integer> stages = new LinkedHashMap<>(), built = new LinkedHashMap<>();

        public void build(String build, int stage) {
            built.put(ResourceLocation.parse(build), stage);
            ClientBuilds.changed();
        }

        @Override
        public Collection<ResourceLocation> all() {
            return stages.keySet();
        }

        @Override
        public Component name(ResourceLocation build) {
            return Component.literal(build.toString());
        }

        @Override
        public ItemStack icon(ResourceLocation build) {
            return ItemStack.EMPTY;
        }

        @Override
        public int stages(ResourceLocation build) {
            return stages.get(build);
        }

        @Override
        public StructurePreview preview(ResourceLocation build, int stage) {
            return null;
        }

        @Override
        public int builtStage(ResourceLocation build) {
            return built.getOrDefault(build, 0);
        }
    }
}
