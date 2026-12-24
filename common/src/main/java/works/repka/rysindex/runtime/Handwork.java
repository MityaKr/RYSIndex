package works.repka.rysindex.runtime;

import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import works.repka.rysindex.content.VanillaContent;
import works.repka.rysindex.model.Stack;

/**
 * Где времени у рецепта не бывает: щёлкнул по выходу, и предмет в руке. Так работают верстак, камнерез, стол кузнеца
 * и другие мгновенные блоки игры. Рецепт без времени на любой другой станции значит другое: время есть, но мод его
 * не сказал ({@link RateCalc.Info#untimed} без {@link RateCalc.Info#byHand}).
 */
final class Handwork {
    private static final Set<ResourceLocation> CATEGORIES = Set.of(VanillaContent.CRAFTING, VanillaContent.STONECUTTING, VanillaContent.SMITHING);
    private static final Set<Item> BLOCKS = Set.of(Items.CRAFTING_TABLE, Items.STONECUTTER, Items.SMITHING_TABLE, Items.ANVIL,
        Items.CHIPPED_ANVIL, Items.DAMAGED_ANVIL, Items.GRINDSTONE, Items.LOOM, Items.CARTOGRAPHY_TABLE);
    /** Верстаки модов по общему тегу NeoForge. */
    private static final TagKey<Item> TABLES = TagKey.create(Registries.ITEM,
        ResourceLocation.fromNamespaceAndPath("c", "player_workstations/crafting_tables"));

    private Handwork() {}

    static boolean is(ResourceLocation category, List<Stack> stations) {
        if (CATEGORIES.contains(category)) return true;
        for (Stack s : stations) {
            if (s.key() instanceof Item item && (BLOCKS.contains(item) || item.builtInRegistryHolder().is(TABLES))) return true;
        }
        return false;
    }
}
