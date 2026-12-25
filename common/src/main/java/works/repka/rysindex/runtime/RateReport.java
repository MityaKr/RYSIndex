package works.repka.rysindex.runtime;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import works.repka.rysindex.model.Stack;

/**
 * Отчёт калькулятора темпа: таблица для людей (тот же вид, что {@code reports/flows.md} сборки) и JSON для сверки с
 * моделью сборки. Файлы ложатся в {@code config/rysindex/reports/}.
 */
public final class RateReport {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Строка таблицы: шаг с машинами. */
    public record Row(Stack output, String process, String machine, String stage, int machines, double exact, double perMinute) {}

    private RateReport() {}

    public static List<Row> rows(RateCalc calc) {
        List<Row> out = new ArrayList<>();
        RateModel.Result r = calc.result();
        if (r == null) return out;
        for (RateModel.Step s : r.steps.values()) {
            if (s.kind != RateModel.Kind.MADE || s.made() <= RateModel.EPS) continue;
            RateCalc.Info i = calc.info(s.key);
            if (i == null) continue;
            String process = i.option == null ? "" : i.option.category.title.getString();
            out.add(new Row(i.stack, process, RateCalc.machineName(i), RateCalc.stageLabel(i), s.counted() ? s.machines : -1,
                s.counted() ? s.exact : Double.NaN, s.made()));
        }
        return out;
    }

    public static String markdown(RateCalc calc) {
        RateModel.Result r = calc.result();
        if (r == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(calc.target.name().getString()).append(", ")
            .append(RateCalc.num(calc.perMinute())).append(' ').append(RateCalc.unit(calc.target)).append("\n\n");
        sb.append("| ").append(tr("rysindex.rate.report.process")).append(" | ").append(tr("rysindex.rate.report.machine"))
            .append(" | ").append(tr("rysindex.rate.report.stage")).append(" | ").append(tr("rysindex.rate.report.count"))
            .append(" | ").append(tr("rysindex.rate.report.exact")).append(" | ").append(tr("rysindex.rate.report.gives")).append(" |\n");
        sb.append("|---|---|---|---|---|---|\n");
        for (Row row : rows(calc)) {
            sb.append("| ").append(row.output.name().getString()).append(" (").append(row.process).append(") | ")
                .append(row.machine).append(" | ").append(row.stage).append(" | ")
                .append(row.machines < 0 ? "—" : Integer.toString(row.machines)).append(" | ")
                .append(Double.isNaN(row.exact) ? "—" : RateCalc.num(row.exact)).append(" | ")
                .append(RateCalc.num(row.perMinute)).append(' ').append(RateCalc.unit(row.output)).append(" |\n");
        }
        sb.append('\n');
        for (String line : summary(calc)) sb.append("- ").append(line).append('\n');
        return sb.toString();
    }

    /** Строки итога: снаружи, контуры, отходы, итого. */
    public static List<String> summary(RateCalc calc) {
        List<String> out = new ArrayList<>();
        RateModel.Result r = calc.result();
        if (r == null) return out;
        List<String> outside = new ArrayList<>();
        if (r.rotation > RateModel.EPS) outside.add(tr("rysindex.rate.rotation") + " " + RateCalc.num(r.rotation) + " SU");
        for (Map.Entry<Object, Double> e : r.outside.entrySet()) outside.add(amount(calc, e.getKey(), e.getValue()));
        out.add(tr("rysindex.rate.report.outside") + ": " + (outside.isEmpty() ? tr("rysindex.rate.nothing") : String.join(", ", outside)));
        for (Map.Entry<Object, double[]> e : r.loops.entrySet()) {
            out.add(Component.translatable("rysindex.rate.report.loop", name(calc, e.getKey()), RateCalc.num(e.getValue()[0]),
                RateCalc.num(e.getValue()[1])).getString());
        }
        if (!r.waste.isEmpty()) {
            List<String> w = new ArrayList<>();
            for (Map.Entry<Object, Double> e : r.waste.entrySet()) w.add(amount(calc, e.getKey(), e.getValue()));
            out.add(tr("rysindex.rate.waste") + ": " + String.join(", ", w));
        }
        int unknown = calc.unknown();
        String machines = unknown == 0 ? Integer.toString(r.machines) : r.machines + " " + Component.translatable("rysindex.rate.machines_more", unknown).getString();
        out.add(Component.translatable("rysindex.rate.report.total", machines,
            r.energy > RateModel.EPS ? Units.energyPerTick(r.energy) : "—").getString());
        return out;
    }

    public static JsonObject json(RateCalc calc) {
        JsonObject o = new JsonObject();
        RateModel.Result r = calc.result();
        o.addProperty("target", calc.target.id().toString());
        o.addProperty("per_minute", calc.perMinute());
        if (r == null) return o;
        JsonArray steps = new JsonArray();
        for (Row row : rows(calc)) {
            JsonObject s = new JsonObject();
            s.addProperty("output", row.output.id().toString());
            s.addProperty("process", row.process);
            s.addProperty("machine", row.machine);
            if (!row.stage.isEmpty()) s.addProperty("stage", row.stage);
            if (row.machines >= 0) {
                s.addProperty("machines", row.machines);
                s.addProperty("exact", round(row.exact));
            }
            s.addProperty("per_minute", round(row.perMinute));
            steps.add(s);
        }
        o.add("steps", steps);
        JsonObject outside = new JsonObject();
        if (r.rotation > RateModel.EPS) outside.addProperty("su", round(r.rotation));
        for (Map.Entry<Object, Double> e : r.outside.entrySet()) outside.addProperty(id(calc, e.getKey()), round(e.getValue()));
        o.add("outside", outside);
        JsonObject loops = new JsonObject();
        for (Map.Entry<Object, double[]> e : r.loops.entrySet()) {
            JsonObject l = new JsonObject();
            l.addProperty("made", round(e.getValue()[0]));
            l.addProperty("used", round(e.getValue()[1]));
            loops.add(id(calc, e.getKey()), l);
        }
        o.add("loops", loops);
        JsonObject waste = new JsonObject();
        for (Map.Entry<Object, Double> e : r.waste.entrySet()) waste.addProperty(id(calc, e.getKey()), round(e.getValue()));
        o.add("waste", waste);
        o.addProperty("machines", r.machines);
        o.addProperty("untimed", calc.unknown());
        o.addProperty("energy_fe_t", round(r.energy));
        o.addProperty("rotation_su", round(r.rotation));
        return o;
    }

    /** Пишет .md и .json. Возвращает путь к .md или null при ошибке. */
    public static @Nullable Path write(RateCalc calc) {
        try {
            Path dir = Config.dir().resolve("reports");
            Files.createDirectories(dir);
            String base = "rate-" + calc.target.id().getPath().replaceAll("[^a-z0-9_.-]", "_") + "-"
                + RateCalc.num(calc.perMinute()).replaceAll("[^0-9]", "_");
            Path md = dir.resolve(base + ".md");
            Files.writeString(md, markdown(calc), StandardCharsets.UTF_8);
            Files.writeString(dir.resolve(base + ".json"), GSON.toJson(json(calc)), StandardCharsets.UTF_8);
            return md;
        } catch (Exception e) {
            works.repka.rysindex.RYSIndex.LOG.warn("Rate report could not be written: {}", e.toString());
            return null;
        }
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    private static String id(RateCalc calc, Object key) {
        RateCalc.Info i = calc.info(key);
        return i == null ? String.valueOf(key) : i.stack.id().toString();
    }

    private static String name(RateCalc calc, Object key) {
        RateCalc.Info i = calc.info(key);
        return i == null ? String.valueOf(key) : i.stack.name().getString();
    }

    private static String amount(RateCalc calc, Object key, double v) {
        RateCalc.Info i = calc.info(key);
        String unit = i == null ? "" : " " + RateCalc.unit(i.stack);
        return name(calc, key) + " " + RateCalc.num(v) + unit;
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
