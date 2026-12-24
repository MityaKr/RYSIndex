package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import works.repka.rysindex.model.ItemRes;

/** Файл доски целей прежних версий: цели из убранного окна «План» и из дерева читаются и пишутся как были. */
class BoardFileTest {
    /** Файл 0.3.21: первая цель закреплена из «Плана» (маршрута нет), вторая из дерева с выбором рецептов. */
    private static final String OLD = """
        [
          {"amount": 1, "item": {"id": "minecraft:comparator", "count": 1}},
          {"amount": 3, "item": {"id": "minecraft:piston", "count": 1},
           "route": {"shortest": true, "picks": {"minecraft:iron_ingot": "minecraft:iron_ingot_from_blasting_raw_iron", "minecraft:cobblestone": ""}}}
        ]""";

    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<Board.Goal> read(JsonArray array) {
        List<Board.Goal> goals = new ArrayList<>();
        Board.read(array, JsonOps.INSTANCE, goals);
        return goals;
    }

    @Test
    void goalsPinnedFromThePlanStay() {
        List<Board.Goal> goals = read(JsonParser.parseString(OLD).getAsJsonArray());
        assertEquals(2, goals.size());
        assertEquals(Items.COMPARATOR, goals.get(0).stack.key());
        assertEquals(1, goals.get(0).amount);
        assertNull(goals.get(0).route);
        assertEquals(3, goals.get(1).amount);
        assertNotNull(goals.get(1).route);
        assertTrue(goals.get(1).route.shortest);
        assertEquals(2, goals.get(1).route.picks.size());
    }

    @Test
    void fileIsWrittenTheSameWay() {
        JsonArray old = JsonParser.parseString(OLD).getAsJsonArray();
        assertEquals(old, Board.write(read(old), JsonOps.INSTANCE));
    }

    /** «Закрепить целью» в «Темпе» пишет то же, что писал «План»: предмет, 1 штука, без маршрута. */
    @Test
    void goalFromTheRateScreenLooksLikeThePlanOne() {
        JsonArray out = Board.write(List.of(new Board.Goal(new ItemRes(new ItemStack(Items.COMPARATOR)), 1)), JsonOps.INSTANCE);
        assertEquals(JsonParser.parseString(OLD).getAsJsonArray().get(0), out.get(0));
    }
}
