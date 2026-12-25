package works.repka.rysindex.stage;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Выданные стадии при переносе игрока на новый UUID: старые складываются со своими у нового, у старого пусто. */
public final class StageCarry {
    private StageCarry() {}

    public static void move(Map<UUID, Set<String>> granted, UUID from, UUID to) {
        Set<String> old = granted.remove(from);
        if (old != null) granted.computeIfAbsent(to, k -> new HashSet<>()).addAll(old);
    }
}
