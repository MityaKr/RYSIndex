package works.repka.rysindex.runtime;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Время станций, у которых оно одно на все рецепты и записано в самой машине, а не в рецепте: JEI его не отдаёт. Числа
 * для станции без улучшений, взяты из кода модов. Время, которое зависит от скорости вала или раскладки линии (Create,
 * последовательная сборка), сюда не ставить: его задаёт игрок или сборка.
 */
public final class StationTimes {
    /** @param ticks один заход; @param energy FE за тик в среднем за заход, 0, если неизвестно */
    public record Time(int ticks, double energy) {}

    /** {@code TileEntityCrusher} и остальные: 200 тиков в конструкторе. Значение это имя поля расхода в {@code UsageConfig}. */
    private static final Map<String, String> MEKANISM = Map.of("crushing", "crusher", "enriching", "enrichmentChamber",
        "smelting", "energizedSmelter", "compressing", "osmiumCompressor", "purifying", "purificationChamber",
        "injecting", "chemicalInjectionChamber", "combining", "combiner", "metallurgic_infusing", "metallurgicInfuser",
        "sawing", "precisionSawmill");
    private static final int MEKANISM_TICKS = 200;

    /** {@code InscriberBlockEntity}: счёт до 200 по 2 за тик (больше 200 на 101-м), потом удар 16 тиков. */
    private static final int INSCRIBER_WORK = 101, INSCRIBER_SMASH = 16;
    /** Он же: 10 AE на единицу скорости за тик счёта. */
    private static final double INSCRIBER_AE = 20;

    /** Поля чужих настроек по имени: null, если мода нет или он устроен иначе. */
    private static final Map<String, Double> FAILED = new HashMap<>();

    private StationTimes() {}

    public static @Nullable Time of(ResourceLocation category) {
        if (category.getNamespace().equals("mekanism")) {
            String usage = MEKANISM.get(category.getPath());
            return usage == null ? null : new Time(MEKANISM_TICKS, read("mekanism:" + usage, () -> mekanism(usage)));
        }
        if (category.getNamespace().equals("ae2") && category.getPath().equals("inscriber")) {
            int ticks = INSCRIBER_WORK + INSCRIBER_SMASH;
            return new Time(ticks, read("ae2", () -> INSCRIBER_AE * INSCRIBER_WORK / ticks / aePerFe()));
        }
        return null;
    }

    private interface Reader {
        double read() throws ReflectiveOperationException;
    }

    private static double read(String what, Reader reader) {
        Double failed = FAILED.get(what);
        if (failed != null) return failed;
        try {
            return reader.read();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            FAILED.put(what, 0.0);
            return 0;
        }
    }

    /** Расход машины Mekanism в FE за тик из настроек сервера, как их видит клиент. */
    private static double mekanism(String field) throws ReflectiveOperationException {
        Object usage = Class.forName("mekanism.common.config.MekanismConfig").getField("usage").get(null);
        Object value = usage.getClass().getField(field).get(usage);
        long joules = ((Number) value.getClass().getMethod("getOrDefault").invoke(value)).longValue();
        Class<?> unit = Class.forName("mekanism.common.util.UnitDisplayUtils$EnergyUnit");
        Object fe = unit.getField("FORGE_ENERGY").get(null);
        return ((Number) unit.getMethod("convertTo", long.class).invoke(fe, joules)).doubleValue();
    }

    /** Сколько AE в одном FE по настройке AE2, обычно 0,5. */
    private static double aePerFe() throws ReflectiveOperationException {
        Class<?> unit = Class.forName("appeng.api.config.PowerUnit");
        double ratio = unit.getField("conversionRatio").getDouble(unit.getField("FE").get(null));
        if (ratio <= 0) throw new IllegalStateException("PowerUnit.FE " + ratio);
        return ratio;
    }
}
