package works.repka.rysindex.neoforge;

import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import works.repka.ryscore.rate.RateSource;
import works.repka.rysindex.RYSIndex;
import works.repka.rysindex.content.SourceView;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.ItemRes;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.model.Stack;
import works.repka.rysindex.runtime.CraftTree;
import works.repka.rysindex.runtime.Indexer;
import works.repka.rysindex.runtime.Lookup;
import works.repka.rysindex.runtime.Snapshot;
import works.repka.rysindex.runtime.Stations;

/**
 * Сценарий {@code trees}: пути, которые дерево берёт само для обычных предметов сборки, строками в
 * {@code trees.txt} папки игры. С {@code -Drysindex.autotest.dump=true} рядом пишется {@code trees.jsonl}: все рецепты
 * вокруг этих предметов, чтобы разбирать выбор без игры. В боевой jar класс не входит.
 */
final class AutoTestTrees {
    private static final int DUMP_LIMIT = 5000, DUMP_DEPTH = 5;

    private AutoTestTrees() {}

    /** Предметы из свойства через запятую: id или «@часть данных» (контроллер машины отличается только ими). */
    static List<String> names(String property) {
        List<String> out = new ArrayList<>();
        for (String id : System.getProperty(property, "").split(",")) if (!id.isBlank()) out.add(id.trim());
        return out;
    }

    static void open(String name, java.util.function.Consumer<Stack> screen) {
        Stack s = find(name);
        if (s != null) screen.accept(s);
    }

    private static Stack find(String name) {
        if (name.startsWith("@")) {
            for (Stack s : Indexer.snapshot().stacks) if (s.item().getComponentsPatch().toString().contains(name.substring(1))) return s;
        } else {
            ResourceLocation key = ResourceLocation.tryParse(name);
            if (key != null && BuiltInRegistries.ITEM.containsKey(key)) return new ItemRes(new ItemStack(BuiltInRegistries.ITEM.get(key)));
        }
        RYSIndex.LOG.warn("[trees] нет предмета {}", name);
        return null;
    }

    static List<Stack> targets() {
        List<Stack> out = new ArrayList<>();
        for (String name : names("rysindex.autotest.trees")) {
            Stack s = find(name);
            if (s != null) out.add(s);
        }
        return out;
    }

    static void report() {
        StringBuilder sb = new StringBuilder();
        for (Stack target : targets()) {
            for (boolean stock : new boolean[] {true, false}) {
                CraftTree.clearShared();
                long t0 = System.nanoTime();
                CraftTree tree = new CraftTree(target, Long.MAX_VALUE / 4);
                tree.useInventory = stock;
                tree.autocraft = false;
                tree.recompute();
                long ms = (System.nanoTime() - t0) / 1_000_000;
                sb.append("== ").append(target.name().getString()).append(" [").append(target.id()).append("] ")
                    .append(stock ? "дерево" : "темп").append(": шагов ").append(tree.steps).append(", глубина ").append(tree.maxDepth)
                    .append(", просмотрено ").append(tree.examined()).append(", ").append(ms).append(" мс\n");
                node(sb, tree.root);
                RYSIndex.LOG.info("[trees] {} {}: шагов {}, глубина {}, просмотрено {}, {} мс", target.id(), stock ? "дерево" : "темп",
                    tree.steps, tree.maxDepth, tree.examined(), ms);
            }
        }
        write("trees.txt", sb.toString());
    }

    private static void node(StringBuilder sb, CraftTree.Node n) {
        sb.append("  ".repeat(n.depth)).append(n.needed).append("× ").append(n.stack.name().getString()).append(" [").append(n.stack.id()).append("]");
        CraftTree.Option o = n.chosen();
        if (n.depth > 0 && n.satisfied()) sb.append(" есть");
        else if (n.depth > 0 && n.remaining() == 0) sb.append(" излишек");
        else if (o == null) sb.append(" СЫРЬЁ").append(n.sources == null || n.sources.isEmpty() ? "" : " · " + n.sources)
            .append(" 0/").append(n.options == null ? 0 : n.options.size());
        else {
            sb.append(" <- ").append(o.category.title.getString()).append(" {").append(o.recipe.id()).append("} ").append(n.choice + 1).append('/').append(n.options.size());
            if (n.stationMissing) sb.append(" НЕТ СТАНЦИИ");
            if (n.toBuild != null) sb.append(" СНАЧАЛА ПОСТРОИТЬ ").append(n.toBuild.stage());
            if (n.truncated) sb.append(" НЕ РАСКРЫТО");
        }
        sb.append('\n');
        for (CraftTree.Node c : n.children) node(sb, c);
    }

    private static void write(String name, String text) {
        try {
            Files.writeString(file(name), text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            RYSIndex.LOG.error("[trees]", e);
        }
    }

    private static Path file(String name) {
        return Minecraft.getInstance().gameDirectory.toPath().resolve(name);
    }

    // ---- выгрузка рецептов: порциями, чтобы игра не вставала ----

    private record Queued(Stack stack, int depth) {}

    private static final ArrayDeque<Queued> QUEUE = new ArrayDeque<>();
    private static final Set<Object> SEEN = new HashSet<>();
    private static final Map<RecipeView, Integer> RECIPES = new IdentityHashMap<>();
    private static JsonWriter json;
    private static int resources;

    static boolean dumping() {
        return Boolean.getBoolean("rysindex.autotest.dump");
    }

    /** @return true, когда всё выгружено */
    static boolean dump() {
        if (!dumping()) return true;
        try {
            if (json == null) {
                Writer w = Files.newBufferedWriter(file("trees.jsonl"), StandardCharsets.UTF_8);
                json = new JsonWriter(w);
                json.setLenient(true);
                for (Stack t : targets()) push(t, 0);
            }
            long until = System.nanoTime() + 150_000_000L;
            while (!QUEUE.isEmpty() && resources < DUMP_LIMIT && System.nanoTime() < until) resource(QUEUE.poll());
            if (!QUEUE.isEmpty() && resources < DUMP_LIMIT) return false;
            json.close();
            RYSIndex.LOG.info("[trees] выгружено ресурсов {}, рецептов {}", resources, RECIPES.size());
        } catch (IOException e) {
            RYSIndex.LOG.error("[trees]", e);
        }
        return true;
    }

    private static void push(Stack s, int depth) {
        if (SEEN.add(s.key())) QUEUE.add(new Queued(s, depth));
    }

    private static void resource(Queued q) throws IOException {
        resources++;
        Stack s = q.stack();
        List<Integer> made = new ArrayList<>(), used = new ArrayList<>();
        List<String> sources = new ArrayList<>();
        for (Lookup.Group g : Lookup.find(s, Lookup.Mode.RECIPES)) {
            for (RecipeView r : g.recipes()) {
                if (!r.isCrafting()) {
                    if (r instanceof SourceView sv && sources.size() < 12) sources.add(g.category().id.getPath() + ":" + sv.id() + ":" + sv.name().getString());
                    continue;
                }
                made.add(recipe(new Snapshot.Entry(g.category(), r)));
                if (q.depth() < DUMP_DEPTH) for (Ing ing : r.inputs()) for (int i = 0; i < Math.min(2, ing.options.size()); i++) push(ing.options.get(i), q.depth() + 1);
                r.release();
            }
        }
        for (Snapshot.Entry e : Indexer.snapshot().consuming(s)) used.add(recipe(e));
        json.beginObject().name("res").value(key(s)).name("name").value(s.name().getString()).name("fluid").value(s.item().isEmpty());
        json.name("damageable").value(s.item().isDamageableItem()).name("rarity").value(s.item().isEmpty() ? "" : s.item().getRarity().toString());
        json.name("tags").beginArray();
        for (String t : s.tags()) json.value(t);
        json.endArray().name("sources").beginArray();
        for (String t : sources) json.value(t);
        json.endArray().name("made").beginArray();
        for (int i : made) json.value(i);
        json.endArray().name("used").beginArray();
        for (int i : used) json.value(i);
        json.endArray().endObject();
        json.jsonValue("\n");
    }

    private static int recipe(Snapshot.Entry e) throws IOException {
        Integer known = RECIPES.get(e.recipe());
        if (known != null) return known;
        int n = RECIPES.size();
        RECIPES.put(e.recipe(), n);
        RecipeView r = e.recipe();
        json.beginObject().name("recipe").value(n).name("id").value(String.valueOf(r.id())).name("cat").value(e.category().id.toString())
            .name("title").value(e.category().title.getString()).name("state").value(Stations.state(e.category()).name())
            .name("station").value(e.category().stations.isEmpty() ? "" : key(e.category().stations.get(0))).name("ticks").value(r.ticks());
        RateSource rate = null;
        try {
            rate = r.rateSource();
        } catch (RuntimeException ignored) {
            // без темпа
        }
        if (rate != null) {
            int first = 0;
            for (RateSource.Stage st : rate.rateStages()) if (first == 0 && st.locked() == null) first = st.number();
            RateSource.Result res = rate.rateAt(RateSource.Setup.plain());
            json.name("stage").value(first).name("main").value(res.main() < res.outs().size() && res.outs().get(res.main()).item() != null
                ? BuiltInRegistries.ITEM.getKey(res.outs().get(res.main()).item().getItem()).toString() : "");
        }
        json.name("in").beginArray();
        for (Ing ing : r.inputs()) {
            json.beginArray();
            Set<String> seen = new LinkedHashSet<>();
            for (Stack o : ing.options) if (seen.size() < 16 && seen.add(key(o))) stack(o);
            json.endArray();
        }
        json.endArray().name("out").beginArray();
        for (Stack o : r.outputs()) stack(o);
        json.endArray().endObject();
        json.jsonValue("\n");
        return n;
    }

    private static void stack(Stack s) throws IOException {
        json.beginArray().value(key(s)).value(s.amount).value(s.chance);
        ItemStack item = s.item();
        if (!item.isEmpty() && !item.getComponentsPatch().isEmpty()) {
            var ops = Minecraft.getInstance().level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            json.value(DataComponentPatch.CODEC.encodeStart(ops, item.getComponentsPatch()).resultOrPartial().map(Object::toString).orElse("?"));
        }
        var cap = item.isEmpty() ? null : item.copy().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
        if (cap != null) {
            StringBuilder sb = new StringBuilder("tank");
            for (int i = 0; i < cap.getTanks(); i++) sb.append(' ').append(BuiltInRegistries.FLUID.getKey(cap.getFluidInTank(i).getFluid()));
            json.value(sb.toString());
        }
        json.endArray();
    }

    private static String key(Stack s) {
        return s.type() + "|" + s.id();
    }
}
