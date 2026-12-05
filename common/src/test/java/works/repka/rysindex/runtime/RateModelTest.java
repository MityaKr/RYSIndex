package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Счёт калькулятора темпа. Линия «Каркас: жар» повторяет gen/flows сборки «Двигатель Разрушения»
 * (lines_proto.py, отчёт reports/flows.md): числа обязаны совпасть.
 */
class RateModelTest {
    static final String HOT = "hot_coolant", COLD = "cold_coolant", COKE = "coke", COAL = "coal", ASH = "ash", WATER = "water";
    /** Миксер Create на 256 об/мин: 57 тиков на смешивание (gen/flows/lines_proto.py). */
    static final double MIXER_OPS = 1200.0 / 57;

    static final class Book implements RateModel.Book {
        final Map<Object, RateModel.Proc> procs = new HashMap<>();
        final Set<Object> ready = new HashSet<>();

        Book add(Object key, RateModel.Proc p) {
            procs.put(key, p);
            return this;
        }

        @Override
        public RateModel.Proc proc(Object key) {
            return procs.get(key);
        }

        @Override
        public boolean ready(Object key) {
            return ready.contains(key);
        }
    }

    static Book karkas(double heatRate) {
        return new Book()
            // Жаровой контур на коксе: потоки в минуту на машину ступени I (рецепт MMR heat_loop/coke)
            .add(HOT, new RateModel.Proc("heat_loop/coke").perMinute(heatRate).in(COLD, 6000).in(COKE, 1.5)
                .out(HOT, 6000).out(ASH, 6).power(0, 2048 * heatRate))   // gen/flows: мощность растёт с множителем
            .add(COLD, new RateModel.Proc("cold_coolant/mixing").perMinute(MIXER_OPS).in(ASH, 1).in(WATER, 1000)
                .out(COLD, 1000).power(0, 1024))
            .add(COKE, new RateModel.Proc("coke_oven").perMinute(1200.0 / 6000).in(COAL, 16).out(COKE, 16));
    }

    @Test
    void karkasHoldMatchesFlows() {
        RateModel.Result r = RateModel.solve(HOT, 48_000, karkas(1));
        assertMachines(r, HOT, 8, 8);
        assertMachines(r, COKE, 4, 3.75);
        assertMachines(r, COLD, 3, 2.28);
        assertEquals(18_719, Math.round(r.rotation));
        assertEquals(12, r.outside.get(COAL), 1e-6);
        assertEquals(48_000, r.outside.get(WATER), 1e-6);
        assertFalse(r.outside.containsKey(ASH), "зола закрыта контуром");
        double[] ash = r.loops.get(ASH);
        assertNotNull(ash);
        assertEquals(48, ash[0], 1e-6);
        assertEquals(48, ash[1], 1e-6);
        assertEquals(RateModel.Kind.LOOP, r.step(ASH).kind);
        assertTrue(r.waste.isEmpty());
        assertEquals(15, r.machines);
    }

    @Test
    void karkasBreachMatchesFlows() {
        RateModel.Result r = RateModel.solve(HOT, 120_000, karkas(1));
        assertMachines(r, HOT, 20, 20);
        assertMachines(r, COKE, 10, 9.38);
        assertMachines(r, COLD, 6, 5.7);
        assertEquals(46_797, Math.round(r.rotation));
        assertEquals(30, r.outside.get(COAL), 1e-6);
        assertEquals(120_000, r.outside.get(WATER), 1e-6);
    }

    @Test
    void stageMultiplierShrinksLastStep() {
        // ступень II: ×3 к темпу, те же потоки на выполнение
        RateModel.Result r = RateModel.solve(HOT, 48_000, karkas(3));
        assertMachines(r, HOT, 3, 8.0 / 3);
        assertEquals(18_719, Math.round(r.rotation), "вращение на тот же поток не меняется");
    }

    @Test
    void treeSharesAndRepeats() {
        RateModel.Result r = RateModel.solve(HOT, 48_000, karkas(1));
        RateModel.Node root = r.root;
        assertEquals(HOT, root.key);
        assertEquals(2, root.children.size());
        RateModel.Node cold = root.children.get(0);
        assertEquals(48_000, cold.rate, 1e-6);
        RateModel.Node ashNode = cold.children.get(0);
        assertEquals(ASH, ashNode.key);
        assertEquals(RateModel.Kind.LOOP, ashNode.step.kind);
        assertTrue(ashNode.children.isEmpty());
    }

    @Test
    void wasteWhenLineDoesNotUseByproduct() {
        Book b = new Book().add("plate", new RateModel.Proc("press").perMinute(10).in("ingot", 1).out("plate", 1).out("slag", 0.5));
        RateModel.Result r = RateModel.solve("plate", 30, b);
        assertMachines(r, "plate", 3, 3);
        assertEquals(15, r.waste.get("slag"), 1e-9);
        assertEquals(30, r.outside.get("ingot"), 1e-9);
    }

    @Test
    void untimedStepCountsInputsButNotMachines() {
        Book b = new Book().add("board", new RateModel.Proc("sequenced").in("blank", 1).in("wire", 2).out("board", 1));
        RateModel.Result r = RateModel.solve("board", 6, b);
        assertFalse(r.step("board").counted());
        assertEquals(0, r.machines);
        assertEquals(12, r.outside.get("wire"), 1e-9);
        assertTrue(r.untimed.contains("board"));
        // темп вручную: 4 платы в минуту на линию
        b.procs.get("board").perMinute(4);
        RateModel.Result m = RateModel.solve("board", 6, b);
        assertMachines(m, "board", 2, 1.5);
        assertEquals(0.75, m.step("board").load, 1e-9);
    }

    @Test
    void readyStopsBranch() {
        Book b = new Book()
            .add("etched", new RateModel.Proc("etch").perMinute(1.6).in("exposed", 1).in("bile", 150).out("etched", 1))
            .add("exposed", new RateModel.Proc("uv").perMinute(1.5).in("blank", 1).out("exposed", 1));
        b.ready.add("exposed");
        RateModel.Result r = RateModel.solve("etched", 6, b);
        assertMachines(r, "etched", 4, 3.75);
        assertEquals(RateModel.Kind.READY, r.step("exposed").kind);
        assertEquals(6, r.outside.get("exposed"), 1e-9);
        assertFalse(r.outside.containsKey("blank"));
    }

    @Test
    void boostConsumptionAndChance() {
        // присадка ×2: тот же рецепт вдвое быстрее, 0,5 капсулы в минуту на машину; выход с шансом по среднему
        Book b = new Book().add("packet", new RateModel.Proc("perforator").perMinute(1.6)
            .in("board", 1).boost("capsule", 0.5 / 1.6).out("packet", 1).out("dust", 0.25));
        RateModel.Result r = RateModel.solve("packet", 6, b);
        assertMachines(r, "packet", 4, 3.75);
        assertEquals(3.75 * 0.5, r.outside.get("capsule"), 1e-9);
        assertEquals(1.5, r.waste.get("dust"), 1e-9);
    }

    @Test
    void cycleDoesNotLoopForever() {
        Book b = new Book()
            .add("a", new RateModel.Proc("a").perMinute(1).in("b", 1).out("a", 1))
            .add("b", new RateModel.Proc("b").perMinute(1).in("a", 0.5).in("ore", 1).out("b", 1));
        RateModel.Result r = RateModel.solve("a", 2, b);
        assertMachines(r, "a", 2, 2);
        assertEquals(1, r.outside.get("a"), 1e-9, "петля через цель уходит наружу");
        assertEquals(2, r.outside.get("ore"), 1e-9);
    }

    @Test
    void roundingTolerance() {
        assertEquals(8, RateModel.machines(8.0000000001));
        assertEquals(0, RateModel.machines(0));
        assertEquals(1, RateModel.machines(0.01));
    }

    static void assertMachines(RateModel.Result r, Object key, int machines, double exact) {
        RateModel.Step s = r.step(key);
        assertNotNull(s, "шаг " + key);
        assertEquals(machines, s.machines, "машин " + key);
        assertEquals(exact, s.exact, 0.006, "точно " + key);
    }
}
