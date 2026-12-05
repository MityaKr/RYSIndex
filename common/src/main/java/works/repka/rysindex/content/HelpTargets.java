package works.repka.rysindex.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Цели страницы справки по одной, без реестров игры (поэтому проверяется обычным тестом). */
final class HelpTargets {
    private HelpTargets() {}

    /** Массив раскрывается, остальное как есть: строка-id, «#тег» или объект. */
    static List<JsonElement> parts(JsonElement e) {
        List<JsonElement> out = new ArrayList<>();
        if (e == null || e.isJsonNull()) return out;
        if (e.isJsonArray()) {
            for (JsonElement el : e.getAsJsonArray()) out.addAll(parts(el));
        } else {
            out.add(e);
        }
        return out;
    }

    private static final Pattern CONCEPT = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    /** Id понятия из поля {@code concept} (0.3.14): {@code "prolom:flow"}; null, если поля нет или id кривой. */
    static String conceptId(JsonObject page) {
        JsonElement e = page.get("concept");
        if (e == null || !e.isJsonPrimitive()) return null;
        String id = e.getAsString().trim();
        return CONCEPT.matcher(id).matches() ? id : null;
    }

    /** Слова для поиска понятия: поле {@code keywords} строкой или массивом, в нижнем регистре, без пустых. */
    static List<String> keywords(JsonObject page) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : parts(page.get("keywords"))) {
            if (!e.isJsonPrimitive()) continue;
            String w = e.getAsString().trim().toLowerCase(Locale.ROOT);
            if (!w.isEmpty() && !out.contains(w)) out.add(w);
        }
        return out;
    }

    /** Объект {@code {"id": ..., "components": {...}}}: страница только у этого подтипа предмета. */
    static boolean hasComponents(JsonElement e) {
        return e != null && e.isJsonObject() && e.getAsJsonObject().has("components");
    }
}
