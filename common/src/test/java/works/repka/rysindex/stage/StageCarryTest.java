package works.repka.rysindex.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StageCarryTest {
    @Test
    void grantedStagesAddUpAndMoveOnce() {
        UUID a = new UUID(1, 1), b = new UUID(2, 2), other = new UUID(3, 3);
        Map<UUID, Set<String>> granted = new HashMap<>();
        granted.put(a, new HashSet<>(Set.of("iron", "steel")));
        granted.put(b, new HashSet<>(Set.of("iron", "magic")));
        granted.put(other, new HashSet<>(Set.of("iron")));
        Map<UUID, Set<String>> want = Map.of(b, Set.of("iron", "steel", "magic"), other, Set.of("iron"));
        StageCarry.move(granted, a, b);
        assertEquals(want, granted);
        StageCarry.move(granted, a, b);
        assertEquals(want, granted, "a repeat changes nothing");
    }

    @Test
    void newPlayerWithoutStages() {
        UUID a = new UUID(1, 1), b = new UUID(2, 2);
        Map<UUID, Set<String>> granted = new HashMap<>(Map.of(a, Set.of("iron")));
        StageCarry.move(granted, a, b);
        assertEquals(Map.of(b, Set.of("iron")), granted);
    }
}
