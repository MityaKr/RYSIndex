package works.repka.rysindex.model;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Понятие (0.3.14, задача 8.6): страница справки без предмета, например «Поток» или «Сдвиг». В списке это отдельная
 * запись со значком страницы, её находит поиск по названию и словам страницы, щелчок открывает карточку со справкой.
 * Предметом не является: не выдаётся и в закладках между заходами не хранится.
 */
public final class ConceptRes extends Stack {
    public static final String TYPE = "rysindex:concept";

    private record Key(ResourceLocation id) {}

    private final ResourceLocation id;
    private final Component title;
    private final ItemStack icon;
    private final Key key;

    public ConceptRes(ResourceLocation id, Component title, ItemStack icon) {
        this.id = id;
        this.title = title;
        this.icon = icon;
        this.key = new Key(id);
    }

    @Override
    public Object key() {
        return key;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public ResourceLocation id() {
        return id;
    }

    @Override
    public Component name() {
        return title;
    }

    public ItemStack icon() {
        return icon;
    }

    @Override
    public void render(GuiGraphics g, int x, int y) {
        g.renderItem(icon, x, y);
    }

    @Override
    public List<Component> tooltipLines() {
        List<Component> lines = new ArrayList<>();
        lines.add(title);
        lines.add(Component.translatable("rysindex.concept.tooltip").withStyle(ChatFormatting.GRAY));
        if (!works.repka.rysindex.runtime.Config.get().showModName) return lines;
        try {
            return ModNameTooltip.finish(lines, works.repka.rysindex.platform.Platform.get().modName(id.getNamespace()));
        } catch (Throwable t) {
            return lines;
        }
    }

    @Override
    public List<String> tags() {
        return List.of();
    }

    @Override
    public boolean same(Stack other) {
        return other instanceof ConceptRes c && c.id.equals(id);
    }

    @Override
    public Stack copy() {
        ConceptRes c = new ConceptRes(id, title, icon);
        c.amount = amount;
        c.chance = chance;
        return c;
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }
}
