package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Время станций из кода модов; без самих модов расход просто неизвестен. */
class StationTimesTest {
    private static StationTimes.Time of(String id) {
        return StationTimes.of(ResourceLocation.parse(id));
    }

    @Test
    void stationsWithOneTimeForAll() {
        assertEquals(new StationTimes.Time(117, 0), of("ae2:inscriber"));
        assertEquals(new StationTimes.Time(200, 0), of("mekanism:crushing"));
        assertEquals(200, of("mekanism:enriching").ticks());
    }

    @Test
    void whatDependsOnTheShaftStaysUnknown() {
        assertNull(of("create:sequenced_assembly"));
        assertNull(of("create:pressing"));
        assertNull(of("mekanism:reaction"));
        assertNull(of("ae2:charger"));
    }
}
