package works.repka.rysindex.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import works.repka.ryscore.rate.RateSource;
import works.repka.ryscore.theme.Theme;
import works.repka.ryscore.theme.ThemeManager;
import works.repka.ryscore.ui.Draw;
import works.repka.ryscore.ui.KeyedScreen;
import works.repka.ryscore.ui.Kit;
import works.repka.ryscore.ui.Loading;
import works.repka.ryscore.ui.Scroller;
import works.repka.ryscore.ui.Type.Weight;
import works.repka.rysindex.client.Keys;
import works.repka.rysindex.content.RateGoals;
import works.repka.rysindex.model.FluidRes;
import works.repka.rysindex.model.Stack;
import works.repka.rysindex.runtime.Board;
import works.repka.rysindex.runtime.CraftTree;
import works.repka.rysindex.runtime.Lookup;
import works.repka.rysindex.runtime.Machines;
import works.repka.rysindex.runtime.RateCalc;
import works.repka.rysindex.runtime.RateModel;
import works.repka.rysindex.runtime.RatePrefs;
import works.repka.rysindex.runtime.RateReport;
import works.repka.rysindex.runtime.Units;

/**
 * Калькулятор темпа (задача 8.8, макеты design/rate-calc): что нужно и сколько в минуту, дерево линии, число машин на
 * каждом шаге, что возить снаружи, контуры и отходы. Ступень, модули и присадки машин RYSMachines считает сама машина
 * (контракт ядра {@code rate.RateSource}). Окно открывается сразу, дерево считается порциями.
 */
public final class RateScreen extends KeyedScreen {
    private static final int PAD = Kit.PAD;
    private static final int ROW = 20;
    private static final int SIDE = 150;
    private static final int INDENT = 11;
    private static final int FOOT = 30;

    private enum Tab { TREE, MACHINES, REPORT }

    @Nullable
    private final Screen parent;
    private final RateCalc calc;
    private RateCalc.Unit unit;
    private Tab tab = Tab.TREE;
    private boolean sideStep;
    private @Nullable Object selected;
    private final Kit.Hits hits = new Kit.Hits();
    private final Kit.Dropdown unitDrop = new Kit.Dropdown();
    private final Scroller scroller = new Scroller();
    private final Scroller sideScroller = new Scroller();
    private float scroll, sideScroll;
    private int px, py, pw, ph, bodyY, bodyH, mainR;
    private @Nullable Stack hovered;
    private @Nullable List<String> tip;
    private int stepperX, stepperY;

    private RateScreen(@Nullable Screen parent, Stack target, double perMinute, @Nullable CraftTree.Route route) {
        super(Component.translatable("rysindex.rate.title"));
        this.parent = parent;
        this.calc = new RateCalc(target, perMinute, route);
        this.unit = RateCalc.Unit.of(RatePrefs.get().unit);
    }

    /** Открыть калькулятор для предмета: последний темп игрока, первая цель сборки или 1 в минуту (жидкость 1000 мБ). */
    public static void open(Stack target) {
        open(target, null);
    }

    /** То же с маршрутом дерева крафта: линия идёт теми же рецептами, что выбраны в дереве. */
    public static void open(Stack target, @Nullable CraftTree.Route route) {
        Double last = RatePrefs.get().last.get(target.id().toString());
        double rate;
        if (last != null) rate = last;
        else {
            List<RateGoals.Goal> goals = RateGoals.goalsFor(target);
            rate = !goals.isEmpty() ? goals.get(0).perMinute() : target instanceof FluidRes ? 1000 : 1;
        }
        open(target, rate, route);
    }

    public static void open(Stack target, double perMinute) {
        open(target, perMinute, null);
    }

    private static void open(Stack target, double perMinute, @Nullable CraftTree.Route route) {
        Minecraft mc = Minecraft.getInstance();
        Screen parent = mc.screen instanceof RateScreen rs ? rs.parent : mc.screen;
        mc.setScreen(new RateScreen(parent, target, perMinute, route));
    }

    /** Куда вернуться. */
    @Nullable
    Screen backTarget() {
        return parent;
    }

    /** Цель сборки по id ({@code rysindex_rates}): для ссылок из справки и книги. */
    public static boolean openGoal(String id) {
        RateGoals.Goal g = RateGoals.goal(id);
        if (g == null) return false;
        open(g.target(), g.perMinute());
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, ThemeManager.get().c("overlay"));
    }

    // ---------------------------------------------------------------- рисование

    @Override
    protected void draw(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.get();
        hits.clear();
        hovered = null;
        tip = null;
        renderBackground(g, mx, my, partialTick);
        pw = Math.min(width - 12, 600);
        py = Kit.panelTop(height);
        ph = height - py * 2;
        px = (width - pw) / 2;
        t.panel(g, px, py, pw, ph);

        calc.advance();
        header(g, t, mx, my);
        if (!calc.ready() || calc.result() == null) {
            Loading.render(g, t, px, py + Kit.HEADER_H, pw, ph - Kit.HEADER_H, "rysindex.rate.loading", calc.examined());
            Overlay.renderToast(this, g);
            return;
        }
        bar(g, t, mx, my);
        bodyY = py + Kit.HEADER_H + Kit.TABS_H + 1;
        bodyH = py + ph - bodyY;
        int sx = px + pw - SIDE;
        mainR = sx - 6;
        switch (tab) {
            case TREE -> tree(g, t, mx, my);
            case MACHINES -> machines(g, t, mx, my);
            case REPORT -> report(g, t, mx, my);
        }
        t.sidebar(g, sx, bodyY, SIDE, bodyH);
        side(g, t, sx, mx, my);

        // раскрытый список единиц поверх всего
        if (unitDrop.open) {
            List<Kit.Option> opts = new ArrayList<>();
            for (RateCalc.Unit u : RateCalc.Unit.values()) opts.add(new Kit.Option(unitLabel(u)));
            Kit.dropdownList(g, t, hits, unitDrop, opts, unit.ordinal(), 90, mx, my, i -> {
                unit = RateCalc.Unit.values()[i];
                RatePrefs.get().unit = unit.id;
                RatePrefs.save();
            });
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        if (hovered != null) hovered.renderTooltip(g, mx, my);
        else if (tip != null) Kit.tooltip(g, t, tip, mx, my);
        g.pose().popPose();
        Overlay.renderToast(this, g);
    }

    private void header(GuiGraphics g, Theme t, int mx, int my) {
        Stack target = calc.target;
        int iconX = px + PAD, iconY = py + 12, by = py + 14;
        Kit.iconTile(g, t, iconX, iconY);
        target.render(g, iconX + 4, iconY + 4);
        if (Kit.over(mx, my, iconX, iconY, 23, 23)) hovered = target;
        int closeX = px + pw - PAD - 18;
        Kit.close(g, t, hits, closeX, by, mx, my, this::onClose);
        // единица
        String ul = unitLabel(unit);
        int uw = Kit.dropdownWidth(ul, 90);
        int ux = closeX - 8 - uw;
        Kit.dropdown(g, t, hits, unitDrop, ux, by + 2, 90, ul, false, mx, my);
        // темп
        stepperX = ux - 4 - 84;
        stepperY = by;
        Kit.stepper(g, t, hits, stepperX, by, 84, RateCalc.num(calc.perMinute() / unit.toMinute), mx, my,
            () -> step(-1), () -> step(1));
        // цели сборки и готовые темпы рецептов, где этот предмет вход
        int gx = stepperX - 8;
        List<RateGoals.Goal> goals = goals();
        float titleX = iconX + 30;
        for (int i = goals.size() - 1; i >= 0; i--) {
            RateGoals.Goal goal = goals.get(i);
            String label = goal.title().getString();
            int w = (int) Math.ceil(Draw.labelWidth(label, 12.5f, Weight.MEDIUM)) + 12;
            if (gx - w < titleX + 80) break;
            gx -= w;
            boolean on = Math.abs(goal.perMinute() - calc.perMinute()) < 1e-6;
            Kit.pill(g, t, hits, gx, by + 2, label, on, mx, my, () -> calc.setPerMinute(goal.perMinute()));
            gx -= 3;
        }
        Kit.headerText(g, t, target.name().getString(), title.getString(), titleX, py, gx - 8 - titleX);
    }

    private @Nullable List<RateGoals.Goal> goals;

    /** Кнопки целей шапки: считаются один раз на окно. */
    private List<RateGoals.Goal> goals() {
        if (goals == null) goals = goalsFor(calc.target);
        return goals;
    }

    /**
     * Цели для предмета: цели сборки ({@code rysindex_rates}) и готовые темпы входов рецептов, которые этот предмет
     * тратят и отвечают контрактом ядра {@code RateSource.rateGoals()} (у цели с нормой RYSMachines «Удержание» и
     * «Рывок»). Рецепты берутся из «Использований» предмета. Цель с той же подписью и тем же темпом не повторяется.
     */
    static List<RateGoals.Goal> goalsFor(Stack target) {
        List<RateGoals.Goal> out = new ArrayList<>(RateGoals.goalsFor(target));
        List<works.repka.rysindex.runtime.Lookup.Group> uses;
        try {
            uses = works.repka.rysindex.runtime.Lookup.find(target, works.repka.rysindex.runtime.Lookup.Mode.USES);
        } catch (RuntimeException e) {
            works.repka.rysindex.RYSIndex.LOG.warn("Rate goals of recipes not found for {}", target.id(), e);
            return out;
        }
        for (works.repka.rysindex.runtime.Lookup.Group g : uses) {
            for (works.repka.rysindex.model.RecipeView r : g.recipes()) {
                List<RateSource.Goal> found;
                RateSource src;
                try {
                    src = r.rateSource();
                    found = src == null ? List.of() : src.rateGoals();
                } catch (RuntimeException e) {
                    // чужой источник не ломает калькулятор
                    continue;
                }
                for (RateSource.Goal goal : found) {
                    Stack s = goal.item() != null ? works.repka.rysindex.model.ItemRes.of(goal.item())
                        : goal.fluid() != null ? new FluidRes(goal.fluid(), 1000) : null;
                    if (s == null || !s.key().equals(target.key()) || !(goal.perMinute() > 0)) continue;
                    String title = goal.title().getString();
                    boolean dup = false;
                    for (RateGoals.Goal o : out) dup |= o.title().getString().equals(title) && Math.abs(o.perMinute() - goal.perMinute()) < 1e-6;
                    if (!dup) out.add(new RateGoals.Goal(src.rateId() + "#" + out.size(), target, goal.perMinute(), goal.title()));
                }
            }
        }
        return out;
    }

    private void bar(GuiGraphics g, Theme t, int mx, int my) {
        int ty = py + Kit.HEADER_H;
        Kit.divider(g, t, px + 0.5f, ty + Kit.TABS_H - 0.5f, pw - 1);
        int tx = px + PAD;
        tx += Kit.sectionTab(g, t, hits, tx, ty, Kit.TABS_H, tr("rysindex.rate.tab.tree"), tab == Tab.TREE, mx, my, () -> tab = Tab.TREE) + 2;
        tx += Kit.sectionTab(g, t, hits, tx, ty, Kit.TABS_H, tr("rysindex.rate.tab.machines"), tab == Tab.MACHINES, mx, my, () -> tab = Tab.MACHINES) + 2;
        Kit.sectionTab(g, t, hits, tx, ty, Kit.TABS_H, tr("rysindex.rate.tab.report"), tab == Tab.REPORT, mx, my, () -> tab = Tab.REPORT);

        // общая настройка справа налево
        RatePrefs p = RatePrefs.get();
        float x = px + pw - PAD;
        float cy = ty + Kit.TABS_H / 2f;
        if (calc.anyModules()) {
            x -= 18;
            toggle(g, t, (int) x, (int) (cy - 5), p.modules, mx, my, () -> {
                p.modules = !p.modules;
                RatePrefs.save();
                calc.resolve();
            });
            String l = tr("rysindex.rate.modules");
            x -= 4 + Kit.capsWidth(l, 10.5f, 0.4f);
            Kit.caps(g, t, l, x, cy, 10.5f, 0.4f);
            x -= 10;
        }
        if (calc.anyBoosts()) {
            x -= 18;
            toggle(g, t, (int) x, (int) (cy - 5), p.boosts, mx, my, () -> {
                p.boosts = !p.boosts;
                RatePrefs.save();
                calc.resolve();
            });
            String l = tr("rysindex.rate.boosts");
            x -= 4 + Kit.capsWidth(l, 10.5f, 0.4f);
            Kit.caps(g, t, l, x, cy, 10.5f, 0.4f);
            x -= 10;
        }
        if (calc.stages() > 0) {
            List<Kit.Segment> segs = new ArrayList<>();
            for (int i = 1; i <= calc.stages(); i++) segs.add(Kit.Segment.of(Machines.roman(i)));
            boolean mixed = calc.mixedStages();
            // «мои»: у каждого шага ступень построенной машины. Есть, только если построенное в линии есть
            int mine = calc.anyBuilt() ? segs.size() : -1;
            if (mine >= 0) segs.add(Kit.Segment.of(tr("rysindex.rate.mine")));
            if (mixed) segs.add(Kit.Segment.of(tr("rysindex.rate.mixed")));
            float w = Kit.segmentedWidth(t, segs);
            float h = 13;
            x -= w;
            int sel = mixed ? segs.size() - 1 : mine >= 0 && !p.stageChosen ? mine : Math.min(p.stage, calc.stages()) - 1;
            Kit.segmented(g, t, hits, x, cy - h / 2f, h, segs, sel, mx, my, i -> {
                if (i >= calc.stages() && i != mine) return;
                p.stageChosen = i != mine;
                p.stage = i == mine ? 1 : i + 1;
                // общая ступень снимает свои ступени шагов
                for (RatePrefs.Step s : p.steps.values()) s.stage = null;
                RatePrefs.save();
                calc.resolve();
            });
            String l = tr("rysindex.rate.stage");
            x -= 4 + Kit.capsWidth(l, 10.5f, 0.4f);
            Kit.caps(g, t, l, x, cy, 10.5f, 0.4f);
        }
    }

    // ---------------------------------------------------------------- дерево

    private record Line(RateModel.Node node, int depth) {}

    private List<Line> lines() {
        List<Line> out = new ArrayList<>();
        RateModel.Result r = calc.result();
        if (r != null && r.root != null) flatten(r.root, 0, out);
        return out;
    }

    private static void flatten(RateModel.Node n, int depth, List<Line> out) {
        out.add(new Line(n, depth));
        for (RateModel.Node c : n.children) flatten(c, depth + 1, out);
    }

    /** Столбцы дерева от правого края основной части. */
    private int colLoad() { return mainR; }
    private int colMach() { return mainR - 54; }
    private int colMachine() { return colMach() - 34 - 118; }
    private int colRate() { return colMachine() - 10; }

    private void tree(GuiGraphics g, Theme t, int mx, int my) {
        float hy = bodyY + 8;
        int dim = t.c("text.dim");
        Kit.caps(g, t, tr("rysindex.rate.col.what"), px + PAD, hy, 10.5f, 0.4f);
        rightCaps(g, t, tr("rysindex.rate.col.rate"), colRate(), hy);
        Kit.caps(g, t, tr("rysindex.rate.col.machine"), colMachine(), hy, 10.5f, 0.4f);
        rightCaps(g, t, tr("rysindex.rate.col.count"), colMach(), hy);
        rightCaps(g, t, tr("rysindex.rate.col.load"), colLoad(), hy);

        List<Line> lines = lines();
        int top = bodyY + 16, h = bodyY + bodyH - top;
        scroll = scroller.update(Math.max(0, lines.size() * ROW - h + 4));
        hits.clip(top, top + h);
        Draw.scissor(g, px + 1, top, px + pw - SIDE, top + h);
        for (int i = 0; i < lines.size(); i++) {
            int y = top + i * ROW - Math.round(scroll);
            if (y + ROW < top || y > top + h) continue;
            row(g, t, lines.get(i), y, mx, my, my >= top && my < top + h);
        }
        g.disableScissor();
        hits.unclip();
    }

    private void row(GuiGraphics g, Theme t, Line line, int y, int mx, int my, boolean inside) {
        RateModel.Node n = line.node;
        RateModel.Step s = n.step;
        RateCalc.Info info = calc.info(n.key);
        Stack stack = info == null ? null : info.stack;
        float cy = y + ROW / 2f;
        int rx = px + 4, rw = mainR - rx + 2;
        boolean sel = n.key.equals(selected) && !n.repeat;
        boolean hot = inside && Kit.over(mx, my, rx, y, rw, ROW);
        if (sel) {
            Draw.roundBox(g, rx, y + 0.5f, rw, ROW - 1, 4f, t.c("card.bg"), t.c("card.border"));
            Draw.round(g, rx - 0.5f, y + 4, 1.5f, ROW - 8, 0.75f, t.c("accent"));
        } else if (hot) {
            Draw.round(g, rx, y + 0.5f, rw, ROW - 1, 4f, Draw.alpha(t.c("slot.hover"), 0.5f));
        }
        Object key = n.key;
        hits.add(rx, y, rw, ROW, b -> {
            if (b == 1 && stack != null) RecipeScreen.open(stack, Lookup.Mode.USES);
            else {
                selected = key;
                sideStep = true;
            }
        });
        // направляющие
        int x0 = px + PAD + line.depth * INDENT;
        for (int d = 0; d < line.depth; d++) {
            float gx = px + PAD + d * INDENT + 5;
            Draw.round(g, gx, y, 0.5f, ROW, 0.02f, t.c("card.border"));
        }
        if (line.depth > 0) Draw.round(g, x0 - INDENT + 5, cy, INDENT - 6, 0.5f, 0.02f, t.c("card.border"));
        // предмет
        if (stack != null) {
            Draw.roundBox(g, x0, y + 1, 18, 18, 3f, t.c("slot.bg"), t.c("slot.border"));
            stack.render(g, x0 + 1, y + 2);
            if (inside && Kit.over(mx, my, x0, y + 1, 18, 18)) hovered = stack;
        }
        int nx = x0 + 22;
        boolean raw = s.kind != RateModel.Kind.MADE || n.repeat;
        String name = stack == null ? String.valueOf(n.key) : stack.name().getString();
        // станцию называет колонка «Машина», под предметом её не повторяем
        String shown = Draw.ellipsize(name, colRate() - 64 - nx, 12.5f, Weight.REGULAR);
        Draw.label(g, shown, nx, cy, 12.5f, Weight.REGULAR, raw ? t.c("text.body") : t.c("text.primary"));
        float tagX = nx + Draw.labelWidth(shown, 12.5f, Weight.REGULAR) + 4;
        // метки сырья
        String tag = null;
        String tone = "mute";
        if (n.cycle) tag = tr("rysindex.rate.tag.cycle");
        else if (s.kind == RateModel.Kind.RAW) tag = tr("rysindex.rate.tag.outside");
        else if (s.kind == RateModel.Kind.READY) tag = tr("rysindex.rate.tag.ready");
        else if (s.kind == RateModel.Kind.LOOP) {
            tag = tr("rysindex.rate.tag.loop");
            tone = "tag";
        } else if (n.repeat) tag = tr("rysindex.rate.tag.repeat");
        if (tag != null && tagX + 30 < colRate() - 50) chip(g, t, tag, tone, tagX, cy);
        // темп
        String rate = RateCalc.num(n.rate);
        String u = stack == null ? "" : RateCalc.unit(stack);
        float uw = Draw.labelWidth(u, 11, Weight.REGULAR);
        Draw.label(g, u, colRate() - uw, cy, 11, Weight.REGULAR, t.c("text.muted"));
        float vw = Draw.labelWidth(rate, 13, Weight.SEMIBOLD);
        Draw.label(g, rate, colRate() - uw - 2.5f - vw, cy, 13, Weight.SEMIBOLD, t.c("text.primary"));

        if (s.kind != RateModel.Kind.MADE || n.repeat || info == null) return;
        // машина
        float mxp = colMachine();
        if (RateCalc.machine(info) != null || info.option != null) {
            g.pose().pushPose();
            g.pose().translate(mxp, cy - 4, 0);
            g.pose().scale(0.5f, 0.5f, 1f);
            machineIcon(g, info, 0, 0);
            g.pose().popPose();
            mxp += 11;
        }
        String mname = Draw.ellipsize(RateCalc.machineName(info), 70, 11.5f, Weight.REGULAR);
        String have = built(info);
        Draw.label(g, mname, mxp, have.isEmpty() ? cy : cy - 3.5f, 11.5f, Weight.REGULAR, t.c("text.body"));
        if (!have.isEmpty()) Draw.label(g, Draw.ellipsize(have, 70, 10.5f, Weight.REGULAR), mxp, cy + 4f, 10.5f, Weight.REGULAR, t.c("state.ok"));
        mxp += Math.max(Draw.labelWidth(mname, 11.5f, Weight.REGULAR), Math.min(70, Draw.labelWidth(have, 10.5f, Weight.REGULAR))) + 4;
        String st = RateCalc.stageLabel(info);
        if (!st.isEmpty()) mxp += tier(g, t, st, mxp, cy) + 3;
        if (info.rate != null && info.setup != null) {
            if (!info.setup.boosts().isEmpty() && mxp < colMach() - 70) mxp += chip(g, t, tr("rysindex.rate.chip.boost"), "fn", mxp, cy) + 3;
            int mods = 0;
            for (int c : info.setup.modules().values()) mods += c;
            if (mods > 0 && mxp < colMach() - 70) mxp += chip(g, t, Component.translatable("rysindex.rate.chip.modules", mods).getString(), "mod", mxp, cy) + 3;
            if (info.rate.capped() && mxp < colMach() - 60) chip(g, t, tr("rysindex.rate.chip.cap"), "warn", mxp, cy);
        }
        if (info.untimed && info.manual > 0 && mxp < colMach() - 50) {
            chip(g, t, RateCalc.num(info.manual) + " " + RateCalc.unit(info.stack), "mute", mxp, cy);
        }
        // машин и загрузка
        if (s.counted() && s.machines > 0) {
            String c = Integer.toString(s.machines);
            float cw = Draw.labelWidth(c, 14, Weight.SEMIBOLD);
            Draw.label(g, c, colMach() - cw, cy, 14, Weight.SEMIBOLD, t.c("text.primary"));
            if (Math.abs(s.exact - s.machines) > 1e-6) {
                String e = RateCalc.num(s.exact);
                Draw.label(g, e, colMach() - cw - 4 - Draw.labelWidth(e, 10.5f, Weight.REGULAR), cy, 10.5f, Weight.REGULAR, t.c("text.dim"));
            }
            int pct = (int) Math.round(s.load * 100);
            String ps = pct + "%";
            float pwid = Draw.labelWidth(ps, 11.5f, Weight.REGULAR);
            Draw.label(g, ps, colLoad() - pwid, cy, 11.5f, Weight.REGULAR, t.c("text.muted"));
            float tx = colLoad() - 18 - 26;
            Draw.round(g, tx, cy - 1, 22, 2, 1, t.c("slot.bg"));
            Draw.round(g, tx, cy - 1, 22 * (float) Math.min(1, s.load), 2, 1, t.c("state.ok"));
        } else if (!s.counted()) {
            // вместо числа машин: руками на верстаке считать нечего, а время неизвестной станции игрок задаёт щелчком по строке
            String why = tr(info.byHand ? "rysindex.rate.by_hand" : "rysindex.rate.chip.no_time");
            if (info.byHand) Draw.label(g, why, colMach() - Draw.labelWidth(why, 10.5f, Weight.REGULAR), cy, 10.5f, Weight.REGULAR, t.c("text.dim"));
            else chip(g, t, why, "warn", colMach() - chipWidth(why), cy);
        }
    }

    /** Предмет станции, а у категории без станций (последовательная сборка) её собственный значок. */
    private static void machineIcon(GuiGraphics g, RateCalc.Info info, int x, int y) {
        Stack machine = RateCalc.machine(info);
        if (machine != null) {
            machine.render(g, x, y);
            return;
        }
        if (info.option == null) return;
        try {
            info.option.category.renderIcon(g, x, y);
        } catch (RuntimeException | LinkageError ignored) {
            // чужой значок не ломает окно
        }
    }

    /** Пометка у построенной машины со ступенями: «построена», если рядом показана та же ступень, иначе «у тебя: II». */
    private static String built(RateCalc.Info info) {
        String stage = RateCalc.builtLabel(info);
        if (!stage.isEmpty() && stage.equals(RateCalc.stageLabel(info))) return tr("rysindex.rate.built_same");
        return stage.isEmpty() ? "" : Component.translatable("rysindex.rate.built", stage).getString();
    }

    // ---------------------------------------------------------------- машины

    private void machines(GuiGraphics g, Theme t, int mx, int my) {
        float hy = bodyY + 8;
        int cName = px + PAD, cSetup = px + PAD + 170, cCount = cSetup + 120, cPower = cCount + 90;
        Kit.caps(g, t, tr("rysindex.rate.col.machine_what"), cName, hy, 10.5f, 0.4f);
        Kit.caps(g, t, tr("rysindex.rate.col.setup"), cSetup, hy, 10.5f, 0.4f);
        rightCaps(g, t, tr("rysindex.rate.col.pcs"), cCount, hy);
        rightCaps(g, t, tr("rysindex.rate.col.power"), Math.min(cPower, mainR), hy);
        RateModel.Result r = calc.result();
        List<RateModel.Step> steps = new ArrayList<>();
        for (RateModel.Step s : r.steps.values()) if (s.kind == RateModel.Kind.MADE && s.made() > RateModel.EPS) steps.add(s);
        int top = bodyY + 16, h = bodyY + bodyH - top;
        scroll = scroller.update(Math.max(0, steps.size() * ROW - h + 4));
        hits.clip(top, top + h);
        Draw.scissor(g, px + 1, top, px + pw - SIDE, top + h);
        for (int i = 0; i < steps.size(); i++) {
            int y = top + i * ROW - Math.round(scroll);
            if (y + ROW < top || y > top + h) continue;
            RateModel.Step s = steps.get(i);
            RateCalc.Info info = calc.info(s.key);
            if (info == null) continue;
            float cy = y + ROW / 2f;
            boolean hot = my >= top && my < top + h && Kit.over(mx, my, px + 4, y, mainR - px - 2, ROW);
            if (hot) Draw.round(g, px + 4, y + 0.5f, mainR - px - 2, ROW - 1, 4f, Draw.alpha(t.c("slot.hover"), 0.5f));
            Object key = s.key;
            hits.add(px + 4, y, mainR - px - 2, ROW, b -> {
                selected = key;
                sideStep = true;
            });
            Stack machine = RateCalc.machine(info);
            Draw.roundBox(g, cName, y + 1, 18, 18, 3f, t.c("slot.bg"), t.c("slot.border"));
            machineIcon(g, info, cName + 1, y + 2);
            if (machine != null && hot && Kit.over(mx, my, cName, y + 1, 18, 18)) hovered = machine;
            String nm = Draw.ellipsize(RateCalc.machineName(info), cSetup - cName - 30, 12.5f, Weight.REGULAR);
            Draw.label(g, nm, cName + 22, cy - 3.5f, 12.5f, Weight.REGULAR, t.c("text.primary"));
            String makes = info.stack.name().getString() + ", " + RateCalc.num(s.made()) + " " + RateCalc.unit(info.stack);
            Draw.label(g, Draw.ellipsize(makes, cSetup - cName - 30, 10.5f, Weight.REGULAR), cName + 22, cy + 4f, 10.5f, Weight.REGULAR, t.c("text.dim"));
            float sx = cSetup;
            String st = RateCalc.stageLabel(info);
            if (!st.isEmpty()) sx += tier(g, t, st, sx, cy) + 3;
            if (info.setup != null) {
                int mods = 0;
                for (int c : info.setup.modules().values()) mods += c;
                if (!info.setup.boosts().isEmpty()) sx += chip(g, t, tr("rysindex.rate.chip.boost"), "fn", sx, cy) + 3;
                if (mods > 0) chip(g, t, Component.translatable("rysindex.rate.chip.modules", mods).getString(), "mod", sx, cy);
            } else if (info.untimed && info.manual > 0) {
                chip(g, t, RateCalc.num(info.manual) + " " + RateCalc.unit(info.stack), "mute", sx, cy);
            }
            String count = s.counted() ? Integer.toString(s.machines) : "—";
            Draw.label(g, count, cCount - Draw.labelWidth(count, 14, Weight.SEMIBOLD), cy, 14, Weight.SEMIBOLD, t.c("text.primary"));
            String power = s.energy > RateModel.EPS ? Units.energyPerTick(s.energy) : s.rotation > RateModel.EPS ? RateCalc.num(s.rotation) + " SU"
                : tr(info.byHand && info.manual <= 0 ? "rysindex.rate.by_hand" : "rysindex.rate.no_data");
            int pr = Math.min(cPower, mainR);
            Draw.label(g, power, pr - Draw.labelWidth(power, 12, Weight.REGULAR), cy, 12, Weight.REGULAR,
                s.energy > RateModel.EPS || s.rotation > RateModel.EPS ? t.c("text.body") : t.c("text.dim"));
        }
        g.disableScissor();
        hits.unclip();
    }

    // ---------------------------------------------------------------- отчёт

    private void report(GuiGraphics g, Theme t, int mx, int my) {
        int x = px + PAD + 2, y = bodyY + 8;
        String head = calc.target.name().getString() + ", " + RateCalc.num(calc.perMinute()) + " " + RateCalc.unit(calc.target);
        Draw.label(g, Draw.ellipsize(head, mainR - x - 150, 13, Weight.SEMIBOLD), x, y + 4, 13, Weight.SEMIBOLD, t.c("text.primary"));
        // кнопки
        String copy = tr("rysindex.rate.copy"), file = tr("rysindex.rate.to_file");
        int fw = (int) Math.ceil(Kit.buttonWidth(file, 12)), cw = (int) Math.ceil(Kit.buttonWidth(copy, 12));
        int bx = mainR - fw;
        Kit.button(g, t, hits, bx, y - 2, fw, 14, file, false, mx, my, () -> {
            java.nio.file.Path p = RateReport.write(calc);
            Overlay.toast(p == null ? tr("rysindex.rate.file_failed") : Component.translatable("rysindex.rate.file_done", p.getFileName().toString()).getString());
        });
        Kit.button(g, t, hits, bx - 4 - cw, y - 2, cw, 14, copy, false, mx, my, () -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(RateReport.markdown(calc));
            Overlay.toast(tr("rysindex.rate.copied"));
        });
        // таблица
        List<RateReport.Row> rows = RateReport.rows(calc);
        int ty = y + 20, tw = mainR - x;
        int th = 14 + rows.size() * 14 + 6;
        t.card(g, x - 2, ty, tw + 2, th);
        boolean anyStage = rows.stream().anyMatch(r -> r.stage() != null && !r.stage().isEmpty());
        int cProc = x + 6, cMachine = x + (int) (tw * 0.38), cCount = x + (int) (tw * 0.74),
            cExact = x + (int) (tw * 0.85), cGives = x + tw - 8;
        // ступень между машиной и числом машин; нет ступеней ни у кого, колонки нет
        int cStage = anyStage ? x + (int) (tw * 0.58) : cCount;
        float hy = ty + 8;
        Kit.caps(g, t, tr("rysindex.rate.report.process"), cProc, hy, 10.5f, 0.4f);
        Kit.caps(g, t, tr("rysindex.rate.report.machine"), cMachine, hy, 10.5f, 0.4f);
        if (anyStage) Kit.caps(g, t, tr("rysindex.rate.report.stage"), cStage, hy, 10.5f, 0.4f);
        rightCaps(g, t, tr("rysindex.rate.report.count"), cCount, hy);
        rightCaps(g, t, tr("rysindex.rate.report.exact"), cExact, hy);
        rightCaps(g, t, tr("rysindex.rate.report.gives"), cGives, hy);
        int ry = ty + 14;
        for (RateReport.Row row : rows) {
            float cy = ry + 7;
            Kit.divider(g, t, x + 4, ry, tw - 10);
            Draw.label(g, Draw.ellipsize(row.output().name().getString(), cMachine - cProc - 6, 12, Weight.REGULAR), cProc, cy, 12, Weight.REGULAR, t.c("text.primary"));
            Draw.label(g, Draw.ellipsize(row.machine(), cStage - cMachine - 6, 12, Weight.REGULAR), cMachine, cy, 12, Weight.REGULAR, t.c("text.body"));
            if (anyStage) Draw.label(g, Draw.ellipsize(row.stage(), cCount - cStage - 30, 12, Weight.REGULAR), cStage, cy, 12, Weight.REGULAR, t.c("text.body"));
            rightLabel(g, row.machines() < 0 ? "—" : Integer.toString(row.machines()), cCount, cy, 12, Weight.SEMIBOLD, t.c("text.primary"));
            rightLabel(g, Double.isNaN(row.exact()) ? "—" : RateCalc.num(row.exact()), cExact, cy, 12, Weight.REGULAR, t.c("text.muted"));
            rightLabel(g, RateCalc.num(row.perMinute()) + " " + RateCalc.unit(row.output()), cGives, cy, 12, Weight.REGULAR, t.c("text.body"));
            ry += 14;
        }
        // итог
        List<String> sum = RateReport.summary(calc);
        int sy = ty + th + 8;
        t.card(g, x - 2, sy, tw + 2, sum.size() * 11 + 8);
        int ly = sy + 4;
        for (String s : sum) {
            Draw.label(g, Draw.ellipsize(s, tw - 12, 12, Weight.REGULAR), x + 6, ly + 5.5f, 12, Weight.REGULAR, t.c("text.body"));
            ly += 11;
        }
        int ny = sy + sum.size() * 11 + 18;
        Draw.info(g, x, ny - 3.5f, 7, t.c("text.muted"));
        Draw.label(g, tr("rysindex.rate.report.where"), x + 10, ny, 11, Weight.REGULAR, t.c("text.muted"));
    }

    // ---------------------------------------------------------------- боковая панель

    private void side(GuiGraphics g, Theme t, int sx, int mx, int my) {
        int x = sx + 7, w = SIDE - 14;
        List<Kit.Segment> segs = List.of(Kit.Segment.of(tr("rysindex.rate.side.summary")), Kit.Segment.of(tr("rysindex.rate.side.step")));
        RateCalc.Info info = selected == null ? null : calc.info(selected);
        boolean step = sideStep && info != null;
        Kit.segmented(g, t, hits, x, bodyY + 6, Kit.SEG_H, stretch(t, segs, w), step ? 1 : 0, mx, my, i -> {
            sideStep = i == 1;
            if (sideStep && selected == null) selected = calc.target.key();
        });
        int top = bodyY + 6 + (int) Kit.SEG_H + 4, bottom = bodyY + bodyH - FOOT;
        hits.clip(top, bottom);
        Draw.scissor(g, sx + 1, top, sx + SIDE, bottom);
        int y = top - Math.round(sideScroll);
        int end = step ? stepPanel(g, t, info, x, y, w, mx, my) : summary(g, t, x, y, w, mx, my);
        sideScroll = sideScroller.update(Math.max(0, end + Math.round(sideScroll) - bottom + 4));
        g.disableScissor();
        hits.unclip();
        // низ панели
        int fy = bodyY + bodyH - FOOT;
        Kit.divider(g, t, sx + 1, fy, SIDE - 1);
        if (step) {
            if (!selected.equals(calc.target.key())) {
                Draw.label(g, tr("rysindex.rate.ready"), x, fy + 11, 12, Weight.REGULAR, t.c("text.body"));
                Draw.label(g, tr("rysindex.rate.ready_hint"), x, fy + 19, 10.5f, Weight.REGULAR, t.c("text.muted"));
                Object key = selected;
                toggle(g, t, x + w - 18, fy + 10, calc.isReady(key), mx, my, () -> calc.setReady(key, !calc.isReady(key)));
            }
        } else {
            String remember = tr(calc.baseline() == null ? "rysindex.rate.remember" : "rysindex.rate.forget");
            int rw = (int) Math.ceil(Kit.buttonWidth(remember, 12));
            Kit.button(g, t, hits, x + w - rw, fy + 8, rw, 14, remember, false, mx, my, () -> {
                if (calc.baseline() == null) calc.remember(setupLabel());
                else calc.forget();
            });
            boolean pinned = Board.contains(calc.target);
            String pin = tr(pinned ? "rysindex.tree.unpin_goal" : "rysindex.rate.pin");
            Kit.button(g, t, hits, x, fy + 8, w - rw - 4, 14, pin, true, mx, my, () -> Overlay.toggleGoal(calc.target));
        }
    }

    private int summary(GuiGraphics g, Theme t, int x, int y, int w, int mx, int my) {
        RateModel.Result r = calc.result();
        RateCalc.Baseline base = calc.baseline();
        if (base != null) {
            Draw.roundBox(g, x, y, w, 20, 4f, t.c("card.bg"), t.c("card.border"));
            Draw.label(g, tr("rysindex.rate.compare"), x + 5, y + 6, 11, Weight.MEDIUM, t.c("text.body"));
            Draw.label(g, Draw.ellipsize(base.label(), w - 10, 11, Weight.REGULAR), x + 5, y + 14, 11, Weight.REGULAR, t.c("text.muted"));
            y += 24;
        }
        // крупные числа
        int bw = (w - 4) / 2;
        // шаги без известного времени в число не вошли: об этом сказано у самого числа
        int unknown = calc.unknown();
        big(g, t, x, y, bw, Integer.toString(r.machines), "", unknown == 0 ? tr("rysindex.rate.machines_total")
                : Component.translatable("rysindex.rate.machines_more", unknown).getString(),
            base == null ? null : delta(r.machines - base.machines(), true));
        big(g, t, x + bw + 4, y, bw, r.energy > RateModel.EPS ? Units.compact(r.energy) : "0", Units.energyUnit() + "/t", tr("rysindex.rate.energy"),
            base == null ? null : delta(r.energy - base.energy(), false));
        y += 33;
        if (r.rotation > RateModel.EPS) {
            y = kv(g, t, null, tr("rysindex.rate.rotation"), RateCalc.num(r.rotation), "SU", x, y, w, mx, my);
        }
        y = section(g, t, tr("rysindex.rate.outside"), x, y, w);
        if (r.outside.isEmpty()) {
            Draw.label(g, tr("rysindex.rate.nothing"), x, y + 5, 11, Weight.REGULAR, t.c("text.muted"));
            y += 12;
        }
        for (Map.Entry<Object, Double> e : r.outside.entrySet()) {
            RateCalc.Info i = calc.info(e.getKey());
            Stack s = i == null ? null : i.stack;
            String name = s == null ? String.valueOf(e.getKey()) : s.name().getString();
            if (base != null && !base.outside().containsKey(e.getKey())) name += " · " + tr("rysindex.rate.new");
            y = kv(g, t, s, name, RateCalc.num(e.getValue()), s == null ? "" : unitShort(s), x, y, w, mx, my);
        }
        if (!r.loops.isEmpty()) {
            y = section(g, t, tr("rysindex.rate.loops"), x, y, w);
            for (Map.Entry<Object, double[]> e : r.loops.entrySet()) {
                RateCalc.Info i = calc.info(e.getKey());
                Stack s = i == null ? null : i.stack;
                double made = e.getValue()[0], used = e.getValue()[1];
                y = kv(g, t, s, s == null ? "" : s.name().getString(), RateCalc.num(used) + "/" + RateCalc.num(made), "", x, y, w, mx, my);
            }
        }
        y = section(g, t, tr("rysindex.rate.waste"), x, y, w);
        if (r.waste.isEmpty()) {
            Draw.label(g, tr("rysindex.rate.no_waste"), x, y + 5, 11, Weight.REGULAR, t.c("text.muted"));
            y += 12;
        } else {
            for (Map.Entry<Object, Double> e : r.waste.entrySet()) {
                RateCalc.Info i = calc.info(e.getKey());
                Stack s = i == null ? null : i.stack;
                y = kv(g, t, s, s == null ? "" : s.name().getString(), RateCalc.num(e.getValue()), s == null ? "" : unitShort(s), x, y, w, mx, my);
            }
            y = callout(g, t, tr("rysindex.rate.waste_warn"), x, y + 2, w);
        }
        return y;
    }

    private int stepPanel(GuiGraphics g, Theme t, RateCalc.Info info, int x, int y, int w, int mx, int my) {
        RateModel.Result r = calc.result();
        RateModel.Step s = r.step(info.key);
        Draw.roundBox(g, x, y, 18, 18, 3f, t.c("slot.bg"), t.c("slot.border"));
        info.stack.render(g, x + 1, y + 1);
        if (Kit.over(mx, my, x, y, 18, 18)) hovered = info.stack;
        Draw.label(g, Draw.ellipsize(info.stack.name().getString(), w - 24, 13, Weight.SEMIBOLD), x + 23, y + 5, 13, Weight.SEMIBOLD, t.c("text.primary"));
        String sub = info.option == null ? tr("rysindex.rate.tag.outside") : RateCalc.machineName(info);
        Draw.label(g, Draw.ellipsize(sub, w - 24, 11, Weight.REGULAR), x + 23, y + 13, 11, Weight.REGULAR, t.c("text.muted"));
        y += 24;
        // рецепт
        CraftTree.Node node = info.node;
        if (node != null && node.options != null && node.options.size() > 1) {
            y = section(g, t, Component.translatable("rysindex.rate.recipe", node.choice + 1, node.options.size()).getString(), x, y, w);
            // не больше пяти строк; окно сдвигается так, чтобы выбранный рецепт был виден
            int n = node.options.size(), from = Math.max(0, Math.min(node.choice - 2, n - 5)), to = Math.min(n, from + 5);
            for (int k = from; k < to; k++) {
                CraftTree.Option o = node.options.get(k);
                boolean on = k == node.choice;
                int ry = y;
                Kit.radioRow(g, t, hits, x, ry, w, 14, on, mx, my, () -> calc.choose(info, o.recipe));
                String label = o.category.title.getString();
                if (o.recipe.ticks() > 0) label += " · " + Units.time(o.recipe.ticks());
                Draw.label(g, Draw.ellipsize(label, w - 22, 11.5f, Weight.REGULAR), x + 5, ry + 7, 11.5f, on ? Weight.MEDIUM : Weight.REGULAR,
                    on ? t.c("text.primary") : t.c("text.body"));
                y += 16;
            }
            if (n > 5) {
                Draw.label(g, Component.translatable("rysindex.rate.recipe_window", from + 1, to, n).getString(), x + 2, y + 3, 10.5f, Weight.REGULAR, t.c("text.muted"));
                y += 12;
            }
        }
        if (!info.kept.isEmpty()) {
            y = section(g, t, tr("rysindex.rate.once"), x, y, w);
            for (Stack k : info.kept) y = note(g, t, k.name().getString(), x, y, w, t.c("text.body"));
        }
        RateSource src = info.source;
        String prefKey = info.prefKey();
        if (src != null && info.setup != null && prefKey != null) {
            List<RateSource.Stage> stages = src.rateStages();
            if (!stages.isEmpty()) {
                y = section(g, t, tr("rysindex.rate.stage_machine"), x, y, w);
                List<Kit.Segment> segs = new ArrayList<>();
                RateSource.Stage lockedSel = null;
                for (RateSource.Stage st : stages) {
                    segs.add(Kit.Segment.of(st.name().getString() + " ×" + Units.trim(st.rate())));
                    if (st.number() == info.setup.stage() && st.locked() != null) lockedSel = st;
                }
                int sel = info.setup.stage() - 1;
                int hov = Kit.segmented(g, t, hits, x, y, 14, stretch(t, segs, w), sel, mx, my, k -> {
                    RatePrefs.get().step(prefKey).stage = k + 1;
                    RatePrefs.save();
                    calc.resolve();
                });
                if (hov >= 0 && stages.get(hov).locked() != null) tip = List.of(stages.get(hov).locked().getString());
                y += 18;
                String have = built(info);
                if (!have.isEmpty()) y = note(g, t, have, x, y, w, t.c("state.ok"));
                if (lockedSel != null) {
                    y = note(g, t, lockedSel.locked().getString(), x, y, w, t.c("text.muted"));
                }
            }
            List<RateSource.Module> mods = src.rateModules();
            if (!mods.isEmpty()) {
                String cap = info.rate != null && info.rate.cap() > 0 ? Component.translatable("rysindex.rate.cap", Units.trim(info.rate.cap())).getString() : "";
                y = section(g, t, tr("rysindex.rate.modules_title"), x, y, w);
                if (!cap.isEmpty()) {
                    float cw = Draw.labelWidth(cap, 10.5f, Weight.REGULAR);
                    Draw.label(g, cap, x + w - cw, y - 6, 10.5f, Weight.REGULAR, t.c("text.dim"));
                }
                for (RateSource.Module m : mods) {
                    int max = m.max(info.setup.stage());
                    int count = info.setup.modules(m.id());
                    Draw.label(g, Draw.ellipsize(m.name().getString(), w - 64, 12, Weight.REGULAR), x, y + 9, 12, Weight.REGULAR, t.c("text.body"));
                    ResourceLocation id = m.id();
                    Kit.stepper(g, t, hits, x + w - 58, y, 58, count + "/" + max, mx, my,
                        () -> setModule(prefKey, info, id, Math.max(0, count - 1)), () -> setModule(prefKey, info, id, Math.min(max, count + 1)));
                    y += 21;
                    if (m.effect() != null) y = note(g, t, m.effect().getString(), x, y - 2, w, t.c("text.muted"));
                }
                if (info.rate != null && info.rate.capped()) {
                    y = callout(g, t, Component.translatable("rysindex.rate.capped", Units.trim(info.rate.cap())).getString(), x, y, w);
                }
            }
            List<RateSource.Boost> boosts = src.rateBoosts();
            if (!boosts.isEmpty()) {
                y = section(g, t, tr("rysindex.rate.boosts_title"), x, y, w);
                for (RateSource.Boost b : boosts) {
                    boolean on = info.setup.boost(b.id());
                    Draw.label(g, Draw.ellipsize(b.name().getString(), w - 26, 12, Weight.REGULAR), x, y + 6, 12, Weight.REGULAR, t.c("text.body"));
                    ResourceLocation id = b.id();
                    toggle(g, t, x + w - 18, y + 1, on, mx, my, () -> setBoost(prefKey, info, id, !on));
                    y += 14;
                    if (b.effect() != null) y = note(g, t, b.effect().getString(), x, y, w, t.c("text.muted"));
                }
            }
        }
        // темп вручную
        if ((info.untimed || info.byStation) && prefKey != null) {
            y = section(g, t, tr("rysindex.rate.manual_title"), x, y, w);
            y = note(g, t, tr(info.byStation ? "rysindex.rate.manual_station" : info.manualFromData ? "rysindex.rate.manual_data" : info.byHand ? "rysindex.rate.manual_hand" : "rysindex.rate.manual_hint"), x, y, w, t.c("text.muted"));
            double cur = info.byStation && s != null && s.proc != null ? s.proc.perMinute * s.proc.out(info.key) : info.manual;
            Kit.stepper(g, t, hits, x, y + 2, 70, cur > 0 ? RateCalc.num(cur) : "—", mx, my,
                () -> setManual(prefKey, Math.max(0, cur - manualStep(cur))), () -> setManual(prefKey, cur + manualStep(cur)));
            Draw.label(g, RateCalc.unit(info.stack), x + 74, y + 11, 11, Weight.REGULAR, t.c("text.muted"));
            y += 24;
        }
        // итог шага
        if (s != null && s.kind == RateModel.Kind.MADE && s.proc != null) {
            y += 4;
            int bh = 38;
            Draw.roundBox(g, x, y, w, bh, 5f, t.c("card.bg"), t.c("card.border"));
            double one = s.proc.perMinute * s.proc.out(info.key);
            line(g, t, tr("rysindex.rate.one_machine"), s.proc.timed() ? RateCalc.num(one) + " " + RateCalc.unit(info.stack) : "—", x + 5, y + 7, w - 10);
            line(g, t, Component.translatable("rysindex.rate.need", RateCalc.num(s.made())).getString(), s.counted() ? Integer.toString(s.machines) : "—", x + 5, y + 18, w - 10);
            line(g, t, tr("rysindex.rate.col.load"), s.counted() && s.machines > 0 ? Math.round(s.load * 100) + "%" : "—", x + 5, y + 29, w - 10);
            y += bh + 4;
        }
        return y;
    }

    // ---------------------------------------------------------------- правки шага

    private void setModule(String prefKey, RateCalc.Info info, ResourceLocation id, int count) {
        RatePrefs.Step st = RatePrefs.get().step(prefKey);
        if (st.modules == null) {
            st.modules = new java.util.LinkedHashMap<>();
            if (info.setup != null) info.setup.modules().forEach((k, v) -> st.modules.put(k.toString(), v));
        }
        if (count <= 0) st.modules.remove(id.toString());
        else st.modules.put(id.toString(), count);
        RatePrefs.save();
        calc.resolve();
    }

    private void setBoost(String prefKey, RateCalc.Info info, ResourceLocation id, boolean on) {
        RatePrefs.Step st = RatePrefs.get().step(prefKey);
        if (st.boosts == null) {
            st.boosts = new java.util.LinkedHashSet<>();
            if (info.setup != null) info.setup.boosts().forEach(k -> st.boosts.add(k.toString()));
        }
        if (on) st.boosts.add(id.toString());
        else st.boosts.remove(id.toString());
        RatePrefs.save();
        calc.resolve();
    }

    private void setManual(String prefKey, double value) {
        RatePrefs.get().step(prefKey).manual = value > 0 ? value : null;
        RatePrefs.save();
        calc.resolve();
    }

    private static double manualStep(double cur) {
        double base = hasShiftDown() ? 10 : 1;
        if (cur >= 1000) return base * 100;
        if (cur >= 100) return base * 10;
        if (cur > 0 && cur < 1) return base * 0.1;
        return base;
    }

    private void step(int dir) {
        double cur = calc.perMinute() / unit.toMinute;
        double base = calc.target instanceof FluidRes ? 1000 : 1;
        double s = base * (hasControlDown() ? 100 : hasShiftDown() ? 10 : 1);
        if (calc.target instanceof FluidRes && cur < 1000 && dir < 0) s = 100;
        double next = Math.max(s > 1 ? s / 10 : 1, cur + dir * s);
        calc.setPerMinute(next * unit.toMinute);
    }

    // ---------------------------------------------------------------- мелкие куски

    private String setupLabel() {
        RatePrefs p = RatePrefs.get();
        List<String> parts = new ArrayList<>();
        if (calc.anyBuilt() && !p.stageChosen) parts.add(tr("rysindex.rate.setup.mine"));
        else if (calc.stages() > 0) parts.add(Component.translatable("rysindex.rate.setup.stage", Machines.roman(Math.min(p.stage, calc.stages()))).getString());
        if (calc.anyBoosts()) parts.add(tr(p.boosts ? "rysindex.rate.setup.boosts" : "rysindex.rate.setup.no_boosts"));
        if (calc.anyModules()) parts.add(tr(p.modules ? "rysindex.rate.setup.modules" : "rysindex.rate.setup.no_modules"));
        parts.add(RateCalc.num(calc.perMinute()) + " " + RateCalc.unit(calc.target));
        return String.join(", ", parts);
    }

    private static String delta(double d, boolean integer) {
        if (Math.abs(d) < 1e-6) return null;
        String v = integer ? Long.toString(Math.round(Math.abs(d))) : Units.compact(Math.abs(d));
        return (d < 0 ? "−" : "+") + v;
    }

    private void big(GuiGraphics g, Theme t, int x, int y, int w, String value, String unitText, String label, @Nullable String delta) {
        Draw.roundBox(g, x, y, w, 29, 5f, t.c("card.bg"), t.c("card.border"));
        Draw.label(g, value, x + 5, y + 10, 20, Weight.SEMIBOLD, t.c("text.primary"));
        float vx = x + 5 + Draw.labelWidth(value, 20, Weight.SEMIBOLD) + 2;
        if (delta != null) {
            boolean good = delta.startsWith("−");
            Draw.label(g, delta, vx, y + 10, 10.5f, Weight.MEDIUM, good ? t.c("state.ok") : t.c("state.bad"));
            vx += Draw.labelWidth(delta, 10.5f, Weight.MEDIUM) + 2;
        }
        if (!unitText.isEmpty()) Draw.label(g, unitText, vx, y + 11, 11, Weight.REGULAR, t.c("text.muted"));
        Draw.label(g, Draw.ellipsize(label, w - 8, 10.5f, Weight.REGULAR), x + 5, y + 22, 10.5f, Weight.REGULAR, t.c("text.muted"));
    }

    private int kv(GuiGraphics g, Theme t, @Nullable Stack icon, String k, String v, String small, int x, int y, int w, int mx, int my) {
        float cy = y + 6.5f;
        int kx = x;
        if (icon != null) {
            g.pose().pushPose();
            g.pose().translate(x, cy - 4, 0);
            g.pose().scale(0.5f, 0.5f, 1f);
            icon.render(g, 0, 0);
            g.pose().popPose();
            if (Kit.over(mx, my, x, (int) (cy - 4), 9, 9)) hovered = icon;
            kx += 12;
        }
        float sw = small.isEmpty() ? 0 : Draw.labelWidth(small, 11, Weight.REGULAR) + 2;
        float vw = Draw.labelWidth(v, 12, Weight.SEMIBOLD);
        Draw.label(g, Draw.ellipsize(k, x + w - kx - vw - sw - 4, 12, Weight.REGULAR), kx, cy, 12, Weight.REGULAR, t.c("text.body"));
        Draw.label(g, v, x + w - sw - vw, cy, 12, Weight.SEMIBOLD, t.c("text.primary"));
        if (!small.isEmpty()) Draw.label(g, small, x + w - sw + 2, cy, 11, Weight.REGULAR, t.c("text.muted"));
        return y + 13;
    }

    private int section(GuiGraphics g, Theme t, String label, int x, int y, int w) {
        Kit.divider(g, t, x, y + 3, w);
        Kit.caps(g, t, label, x, y + 11, 10.5f, 0.4f);
        return y + 18;
    }

    private int note(GuiGraphics g, Theme t, String text, int x, int y, int w, int color) {
        for (String line : wrap(text, w, 11)) {
            Draw.label(g, line, x, y + 4.5f, 11, Weight.REGULAR, color);
            y += 8;
        }
        return y + 2;
    }

    private int callout(GuiGraphics g, Theme t, String text, int x, int y, int w) {
        List<String> lines = wrap(text, w - 18, 11);
        int h = lines.size() * 8 + 8;
        Draw.round(g, x, y, w, h, 4f, Draw.alpha(t.c("state.warn"), 0.14f));
        works.repka.ryscore.ui.Icons.draw(g, works.repka.ryscore.ui.Icons.Shape.WARN, x + 4, y + 4, 7, t.c("state.warn"));
        int ly = y + 4;
        for (String line : lines) {
            Draw.label(g, line, x + 14, ly + 4, 11, Weight.REGULAR, t.c("state.warn"));
            ly += 8;
        }
        return y + h + 4;
    }

    private void line(GuiGraphics g, Theme t, String k, String v, int x, int cy, int w) {
        Draw.label(g, Draw.ellipsize(k, w - 40, 11.5f, Weight.REGULAR), x, cy, 11.5f, Weight.REGULAR, t.c("text.muted"));
        Draw.label(g, v, x + w - Draw.labelWidth(v, 12, Weight.SEMIBOLD), cy, 12, Weight.SEMIBOLD, t.c("text.primary"));
    }

    private float chip(GuiGraphics g, Theme t, String text, String tone, float x, float cy) {
        float w = chipWidth(text);
        int bg, fg;
        switch (tone) {
            case "mod" -> { bg = t.c("chip.mod.bg"); fg = t.c("chip.mod.fg"); }
            case "fn" -> { bg = t.c("chip.fn.bg"); fg = t.c("chip.fn.fg"); }
            case "tag" -> { bg = t.c("chip.tag.bg"); fg = t.c("chip.tag.fg"); }
            case "warn" -> { bg = Draw.alpha(t.c("state.warn"), 0.16f); fg = t.c("state.warn"); }
            default -> { bg = t.c("slot.bg"); fg = t.c("text.muted"); }
        }
        Draw.round(g, x, cy - 5, w, 10, 3f, bg);
        Draw.label(g, text, x + 3.5f, cy, 10.5f, Weight.MEDIUM, fg);
        return w;
    }

    private static float chipWidth(String text) {
        return Draw.labelWidth(text, 10.5f, Weight.MEDIUM) + 7;
    }

    private float tier(GuiGraphics g, Theme t, String text, float x, float cy) {
        float w = Math.max(10, Draw.labelWidth(text, 10.5f, Weight.SEMIBOLD) + 5);
        Draw.roundBox(g, x, cy - 4.5f, w, 9, 2.5f, t.c("button.bg"), t.c("button.border"));
        Draw.label(g, text, x + (w - Draw.labelWidth(text, 10.5f, Weight.SEMIBOLD)) / 2f, cy, 10.5f, Weight.SEMIBOLD, t.c("text.primary"));
        return w;
    }

    private void toggle(GuiGraphics g, Theme t, int x, int y, boolean on, int mx, int my, Runnable action) {
        boolean hot = Kit.over(mx, my, x, y, 18, 10);
        Kit.toggle(g, t, x, y, on, hot);
        hits.add(x, y, 18, 10, b -> action.run());
    }

    private static List<Kit.Segment> stretch(Theme t, List<Kit.Segment> segs, int w) {
        // пункты растягиваются пробелами до ширины панели: подложка сегментов во всю ширину, как в макете
        float have = Kit.segmentedWidth(t, segs);
        if (have >= w - 2) return segs;
        float space = Draw.labelWidth(" ", 12.5f, Weight.REGULAR);
        int pad = (int) ((w - have) / segs.size() / space / 2);
        List<Kit.Segment> out = new ArrayList<>();
        for (Kit.Segment s : segs) out.add(Kit.Segment.of(" ".repeat(pad) + s.label() + " ".repeat(pad)));
        return out;
    }

    private void rightCaps(GuiGraphics g, Theme t, String text, int right, float cy) {
        Kit.caps(g, t, text, right - Kit.capsWidth(text, 10.5f, 0.4f), cy, 10.5f, 0.4f);
    }

    private static void rightLabel(GuiGraphics g, String text, int right, float cy, float size, Weight w, int color) {
        Draw.label(g, text, right - Draw.labelWidth(text, size, w), cy, size, w, color);
    }

    private static List<String> wrap(String text, int w, float size) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (Draw.labelWidth(next, size, Weight.REGULAR) > w && !line.isEmpty()) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    private static String unitShort(Stack s) {
        return Component.translatable(s instanceof FluidRes ? "rysindex.rate.unit.mb_short" : "rysindex.rate.unit.pcs_short").getString();
    }

    private static String unitLabel(RateCalc.Unit u) {
        return Component.translatable("rysindex.rate.per." + u.id).getString();
    }

    private static String tr(String key) {
        return Component.translatable(key).getString();
    }

    // ---------------------------------------------------------------- ввод

    @Override
    protected boolean onPress(double mx, double my, int button) {
        if (hits.click(mx, my, button)) return true;
        if (unitDrop.open) {
            unitDrop.close();
            return true;
        }
        if (!Kit.over(mx, my, px, py, pw, ph)) onClose();
        return true;
    }

    @Override
    protected boolean onScroll(double mx, double my, double scrollX, double scrollY) {
        if (unitDrop.scrolled(mx, my, scrollY)) return true;
        if (Kit.over(mx, my, stepperX, stepperY, 84, 18)) {
            step(scrollY > 0 ? 1 : -1);
            return true;
        }
        if (mx >= px + pw - SIDE) sideScroller.by(-(float) scrollY * ROW * 2);
        else scroller.by(-(float) scrollY * ROW * 2);
        return true;
    }

    @Override
    protected boolean onKey(int key, int scan, int mods) {
        if (unitDrop.keyPressed(key)) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE || Keys.matches(Keys.BACK, key, scan)) {
            onClose();
            return true;
        }
        if (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD) {
            step(1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT) {
            step(-1);
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Для автотеста: калькулятор окна. */
    public RateCalc calc() {
        return calc;
    }

    /** Для автотеста: выбрать шаг и показать панель «Шаг». */
    public void selectForTest(Object key) {
        selected = key;
        sideStep = true;
    }

    /** Для автотеста: выбрать вкладку (0 дерево, 1 машины, 2 отчёт). */
    public void showTab(int index) {
        tab = Tab.values()[Math.max(0, Math.min(2, index))];
    }
}
