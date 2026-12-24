package works.repka.rysindex.content;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Что добывается в мире: породы, руды, земля, песок и брёвна, которые ставит генерация, и то, что из них выпадает.
 * Дерево крафта считает это сырьём, даже если у предмета есть рецепт.
 */
public final class Natural {
    /** Выпадает реже: добыча не на это рассчитывает (палка из листвы). Кремень из гравия 10 %. */
    private static final float MIN_CHANCE = 0.08f;

    private Natural() {}

    /**
     * Предметы и блоки, из которых они выпадают (без самого предмета; пусто, если блок выпадает сам).
     *
     * @param ores блоки из жил генерации ({@link OreData}); без них остаются общие теги
     */
    public static Map<Item, List<Block>> collect(Collection<String> ores, List<LootData.Table> tables) {
        Set<Block> blocks = new LinkedHashSet<>();
        for (TagKey<Block> tag : List.of(BlockTags.BASE_STONE_OVERWORLD, BlockTags.BASE_STONE_NETHER, BlockTags.DIRT, BlockTags.SAND,
            BlockTags.OVERWORLD_NATURAL_LOGS, common("end_stones"), common("gravels"), common("obsidians/normal"), common("ores"),
            common("cobblestones/normal"), common("cobblestones/deepslate"), common("clusters"))) {
            for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) blocks.add(h.value());
        }
        // растения только из самой игры: семена и цветы модов чаще делают, чем находят
        for (TagKey<Block> tag : List.of(BlockTags.FLOWERS, BlockTags.CROPS, BlockTags.SAPLINGS)) {
            for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) {
                if (BuiltInRegistries.BLOCK.getKey(h.value()).getNamespace().equals("minecraft")) blocks.add(h.value());
            }
        }
        blocks.addAll(List.of(Blocks.SUGAR_CANE, Blocks.CACTUS, Blocks.BAMBOO, Blocks.KELP, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM,
            Blocks.LILY_PAD, Blocks.PUMPKIN, Blocks.MELON, Blocks.COCOA, Blocks.NETHER_WART, Blocks.SWEET_BERRY_BUSH, Blocks.MOSS_BLOCK,
            Blocks.GLOWSTONE, Blocks.CRIMSON_STEM, Blocks.WARPED_STEM));
        blocks.add(Blocks.CLAY);
        blocks.add(Blocks.CALCITE);
        // выросший кристалл: аметист и то, что моды кладут в c:clusters
        blocks.add(Blocks.AMETHYST_CLUSTER);
        for (String id : ores) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key != null && BuiltInRegistries.BLOCK.containsKey(key)) blocks.add(BuiltInRegistries.BLOCK.get(key));
        }
        // заражённый булыжник и жилы воздуха добычей не считаются
        blocks.removeIf(b -> b == Blocks.AIR || b instanceof net.minecraft.world.level.block.InfestedBlock);

        Map<String, LootData.Table> byId = new HashMap<>();
        for (LootData.Table t : tables) byId.put(t.id(), t);
        Map<Item, List<Block>> out = new HashMap<>();
        for (Block block : blocks) {
            LootData.Table table = byId.get(block.getLootTable().location().toString());
            if (table == null) {
                // таблиц нет (сервер без RYSIndex): блок выпадает сам
                add(out, block.asItem(), block);
                continue;
            }
            for (LootData.Drop d : table.drops()) {
                if (d.chance() < MIN_CHANCE || LootData.NOTE_SILK.equals(d.note()) || LootData.NOTE_SHEARS.equals(d.note())) continue;
                ResourceLocation id = ResourceLocation.tryParse(d.item());
                if (id == null) continue;
                if (!d.tag()) add(out, BuiltInRegistries.ITEM.get(id), block);
            }
        }
        return out;
    }

    private static void add(Map<Item, List<Block>> out, Item item, Block from) {
        if (item == Items.AIR) return;
        List<Block> list = out.computeIfAbsent(item, k -> new ArrayList<>());
        if (from.asItem() != item && !list.contains(from)) list.add(from);
    }

    private static TagKey<Block> common(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", path));
    }
}
