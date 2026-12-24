package works.repka.rysindex.runtime;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;
import works.repka.rysindex.RYSIndex;

/**
 * Настройки калькулятора темпа у игрока: {@code config/rysindex/rates.json}. Общая ступень и переключатели, единица,
 * последний темп по предмету, настройка шагов (по id источника темпа или рецепта), «беру готовым» по id ресурса.
 */
public final class RatePrefs {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Своя настройка шага; пустые поля берутся из общих. */
    public static final class Step {
        public @Nullable Integer stage;
        public @Nullable Map<String, Integer> modules;
        public @Nullable Set<String> boosts;
        /** Темп вручную: главного выхода в минуту на одну машину. */
        public @Nullable Double manual;

        boolean empty() {
            return stage == null && modules == null && boosts == null && manual == null;
        }
    }

    public int stage = 1;
    /** Общую ступень выбрал игрок. Иначе шаг с построенной машиной считается на её ступени. */
    public boolean stageChosen;
    public boolean boosts;
    public boolean modules;
    public String unit = "minute";
    public Map<String, Double> last = new LinkedHashMap<>();
    public Map<String, Step> steps = new LinkedHashMap<>();
    public Set<String> ready = new LinkedHashSet<>();

    private static RatePrefs instance;

    public static RatePrefs get() {
        if (instance == null) {
            Path file = file();
            if (Files.isRegularFile(file)) {
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    instance = GSON.fromJson(r, RatePrefs.class);
                } catch (Exception e) {
                    RYSIndex.LOG.warn("Rate calculator settings could not be read: {}", e.toString());
                }
            }
            if (instance == null) instance = new RatePrefs();
            // файл до 0.3.22 признака не знал: ступень выше первой мог поставить только игрок
            if (instance.stage > 1) instance.stageChosen = true;
            if (instance.last == null) instance.last = new LinkedHashMap<>();
            if (instance.steps == null) instance.steps = new LinkedHashMap<>();
            if (instance.ready == null) instance.ready = new LinkedHashSet<>();
        }
        return instance;
    }

    public static void save() {
        if (instance == null) return;
        instance.steps.values().removeIf(Step::empty);
        Path file = file();
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            RYSIndex.LOG.warn("Rate calculator settings could not be saved: {}", e.toString());
        }
    }

    public Step step(String id) {
        return steps.computeIfAbsent(id, k -> new Step());
    }

    public @Nullable Step stepOrNull(String id) {
        return steps.get(id);
    }

    private static Path file() {
        return Config.dir().resolve("rates.json");
    }
}
