package works.repka.rysindex.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import works.repka.rysindex.model.Ing;
import works.repka.rysindex.model.ItemRes;

/** Перенос рецепта не тратит зачарованный и названный предмет, а повреждённый берёт последним. */
class SourcePickTest {
    @BeforeAll
    static void game() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Ing ing(ItemStack stack) {
        return Ing.of(new ItemRes(stack));
    }

    private static ItemStack enchanted() {
        ItemStack bow = new ItemStack(Items.BOW);
        Enchantment.Cost cost = Enchantment.constantCost(1);
        Enchantment power = Enchantment.enchantment(Enchantment.definition(HolderSet.direct(), 1, 5, cost, cost, 1, EquipmentSlotGroup.MAINHAND))
            .build(ResourceLocation.withDefaultNamespace("power"));
        bow.enchant(Holder.direct(power), 5);
        return bow;
    }

    private static ItemStack named(String name) {
        ItemStack bow = new ItemStack(Items.BOW);
        bow.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return bow;
    }

    private static ItemStack damaged() {
        ItemStack bow = new ItemStack(Items.BOW);
        bow.setDamageValue(10);
        return bow;
    }

    @Test
    void plainRecipeKeepsSpecialItems() {
        Ing bow = ing(new ItemStack(Items.BOW));
        assertEquals(SourcePick.EXACT, SourcePick.rank(bow, new ItemStack(Items.BOW), false));
        assertEquals(SourcePick.ALTERED, SourcePick.rank(bow, damaged(), false));
        assertEquals(SourcePick.NO, SourcePick.rank(bow, enchanted(), false));
        assertEquals(SourcePick.NO, SourcePick.rank(bow, named("Любимый"), false));
        assertTrue(SourcePick.fits(bow, enchanted()), "рецепту он подходит: игроку говорим, почему не взяли");
        assertEquals(SourcePick.NO, SourcePick.rank(bow, new ItemStack(Items.STICK), false));
        assertEquals(SourcePick.NO, SourcePick.rank(bow, ItemStack.EMPTY, false));
    }

    @Test
    void recipeThatAsksForSpecialItemGetsIt() {
        assertEquals(SourcePick.EXACT, SourcePick.rank(ing(named("Ключ")), named("Ключ"), false));
        assertEquals(SourcePick.ALTERED, SourcePick.rank(ing(named("Ключ")), named("Другой"), false));
    }

    @Test
    void itemThatIsNotLostIsTakenLast() {
        assertEquals(SourcePick.SPECIAL, SourcePick.rank(ing(new ItemStack(Items.BOW)), enchanted(), true), "основа стола кузнеца");
        Ing kept = Ing.kept(List.of(new ItemRes(new ItemStack(Items.BOW))), null);
        assertEquals(SourcePick.SPECIAL, SourcePick.rank(kept, named("Молот"), false));
    }
}
