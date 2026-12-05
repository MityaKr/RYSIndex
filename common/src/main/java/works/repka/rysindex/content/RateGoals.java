package works.repka.rysindex.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;
import works.repka.rysindex.RYSIndex;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.Stack;
import works.repka.rysindex.runtime.Config;

/**
 * Данные сборки для калькулятора темпа: {@code assets/<ns>/rysindex_rates/*.json} и {@code config/rysindex/rates/*.json}.
 * {@code goals}: готовые темпы для предмета («Удержание 6»), их пишет генератор сборки из своих норм;
 * {@code tempo}: темп и мощность рецептов без времени (последовательная сборка Create, ручной крафт).
 * Формат в docs/09-data-formats.md.
 */
public final class RateGoals {
    public static final String FOLDER = "rysindex_rates";

    /** Цель сборки: предмет, темп в минуту, подпись. */
    public record Goal(String id, Stack target, double perMinute, Component title) {}

    /** Темп рецепта без времени: главного выхода в минуту на одну машину и мощность. */
    public record Tempo(ResourceLocation recipe, double perMinute, double rotation, double energy) {}

    private static List<Goal> goals = List.of();
    private static Map<ResourceLocation, Tempo> tempo = Map.of();

    private RateGoals() {}

    public static List<Goal> goals() {
        return goals;
    }

    /** Цели сборки для предмета. */
    public static List<Goal> goalsFor(Stack stack) {
        List<Goal> out = new ArrayList<>();
        for (Goal g : goals) if (g.target.key().equals(stack.key())) out.add(g);
        return out;
    }

    public static @Nullable Goal goal(String id) {
        for (Goal g : goals) if (g.id.equals(id)) return g;
        return null;
    }

    public static @Nullable Tempo tempo(@Nullable ResourceLocation recipe) {
        return recipe == null ? null : tempo.get(recipe);
    }

    public static void reload(ResourceManager manager) {
        List<Goal> g = new ArrayList<>();
        Map<ResourceLocation, Tempo> t = new HashMap<>();
        for (var e : manager.listResources(FOLDER, p -> p.getPath().endsWith(".json")).entrySet()) {
            try (Reader reader = e.getValue().openAsReader()) {
                read(e.getKey().toString(), JsonParser.parseReader(reader).getAsJsonObject(), g, t);
            } catch (Exception ex) {
                RYSIndex.LOG.warn("Rate goals {} could not be read: {}", e.getKey(), ex.toString());
            }
        }
        Path dir = Config.dir().resolve("rates");
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(f -> f.toString().endsWith(".json")).sorted().forEach(f -> {
                    try (Reader reader = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                        read(f.getFileName().toString(), JsonParser.parseReader(reader).getAsJsonObject(), g, t);
                    } catch (Exception ex) {
                        RYSIndex.LOG.warn("Rate goals {} could not be read: {}", f, ex.toString());
                    }
                });
            } catch (Exception ex) {
                RYSIndex.LOG.warn("Rate goals folder could not be read: {}", ex.toString());
            }
        }
        goals = List.copyOf(g);
        tempo = Map.copyOf(t);
    }

    /** Множитель единицы к «в минуту». */
    public static double perMinute(@Nullable String per) {
        if (per == null) return 1;
        return switch (per) {
            case "second" -> 60;
            case "hour" -> 1 / 60.0;
            default -> 1;
        };
    }

    private static void read(String source, JsonObject root, List<Goal> goals, Map<ResourceLocation, Tempo> tempo) {
        for (JsonElement e : JsonStacks.elements(root.get("goals"))) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            Ing ing = JsonStacks.ing(o.get("target"));
            if (ing.isEmpty() || !o.has("rate")) {
                RYSIndex.LOG.warn("Rate goal in {} skipped: needs target and rate", source);
                continue;
            }
            double rate = o.get("rate").getAsDouble() * perMinute(o.has("per") ? o.get("per").getAsString() : null);
            String id = o.has("id") ? o.get("id").getAsString() : source + "#" + goals.size();
            String title = o.has("title") ? o.get("title").getAsString() : id;
            goals.add(new Goal(id, ing.options.get(0), rate, Component.translatableWithFallback(title, title)));
        }
        for (JsonElement e : JsonStacks.elements(root.get("tempo"))) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            ResourceLocation recipe = o.has("recipe") ? ResourceLocation.tryParse(o.get("recipe").getAsString()) : null;
            if (recipe == null || !o.has("rate")) {
                RYSIndex.LOG.warn("Rate tempo in {} skipped: needs recipe and rate", source);
                continue;
            }
            double rate = o.get("rate").getAsDouble() * perMinute(o.has("per") ? o.get("per").getAsString() : null);
            tempo.put(recipe, new Tempo(recipe, rate, o.has("su") ? o.get("su").getAsDouble() : 0, o.has("fe") ? o.get("fe").getAsDouble() : 0));
        }
    }
}
