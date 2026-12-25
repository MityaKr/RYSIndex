package works.repka.rysindex.jei;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Объекты той же формы, что у RYSMachines: {@code ProcessView.proc()}, {@code Proc.ins}, {@code Proc.def.demand()}. */
class ProcessInputsTest {
    public record In(boolean optional) {}

    public record Def(Object demand) {}

    public static final class Proc {
        public final Def def;
        public final List<In> ins;

        Proc(Object demand, In... ins) {
            this.def = new Def(demand);
            this.ins = List.of(ins);
        }
    }

    public record View(Proc proc) {}

    @Test
    void goalOrAnyRealInputCounts() {
        assertTrue(ProcessInputs.any(new View(new Proc("норма", new In(false)))));
        assertTrue(ProcessInputs.any(new View(new Proc("норма"))));
        assertTrue(ProcessInputs.any(new View(new Proc(null, new In(true), new In(false)))));
    }

    @Test
    void cycleWithoutInputsAndForeignRecipesDoNot() {
        assertFalse(ProcessInputs.any(new View(new Proc(null))));
        assertFalse(ProcessInputs.any(new View(new Proc(null, new In(true)))));
        assertFalse(ProcessInputs.any("чужой рецепт"));
    }
}
