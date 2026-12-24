package works.repka.rysindex.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.packs.resources.ResourceManager;
import works.repka.rysindex.RYSIndex;
import works.repka.rysindex.runtime.Bookmarks;
import works.repka.rysindex.runtime.Config;
import works.repka.rysindex.runtime.Indexer;
import works.repka.rysindex.runtime.InventoryView;
import works.repka.rysindex.ui.Lens;
import works.repka.rysindex.ui.Overlay;
import works.repka.rysindex.ui.RecipeScreen;
import works.repka.ryscore.theme.ThemeManager;
import works.repka.ryscore.ui.UiScale;

/** Точка входа клиента. Модуль загрузчика переводит свои события в вызовы этих методов. */
public final class RysIndexClient {
    private static boolean recipesSeen, tagsSeen;
    private static int indexDelay = -1;
    private static final PressGuard PRESSES = new PressGuard();

    private RysIndexClient() {}

    public static void init() {
        Config.get();
        works.repka.ryscore.team.TeamCards.register(RysIndexClient::goalsCard);
        // понятия справки по id для книги и модов (ядро 1.24)
        works.repka.ryscore.links.HelpPages.provide(new works.repka.rysindex.content.HelpContent.Pages());
        dockHost();
        RYSIndex.LOG.info("{} client ready", RYSIndex.NAME);
    }

    /**
     * RYSIndex ставит панель кнопок семьи (кор) в верх своей левой колонки и по настройке заменяет ею панель FTB.
     * Кнопки FTB, которые заменены модами семьи, не показываются; значки кнопок FTB этих модов свои.
     */
    private static void dockHost() {
        works.repka.ryscore.dock.Dock.setHost(new works.repka.ryscore.dock.Dock.Host() {
            @Override
            public boolean hosts(Screen screen) {
                return screen instanceof AbstractContainerScreen<?> && works.repka.rysindex.ui.Overlay.active(screen);
            }

            @Override
            public boolean replacesFtb(Screen screen) {
                return hosts(screen) && Config.get().replaceFtbSidebar;
            }
        });
        if (works.repka.rysindex.platform.Platform.get().isModLoaded("rysteams")) works.repka.ryscore.dock.DockButtons.hideFtb("ftbteams_my_team");
        works.repka.ryscore.dock.DockButtons.styleFtb("rysteams_team",
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(RYSIndex.MOD_ID, "textures/gui/dock/rysteams_team.png"), 0xFF4C8DF5, 1);
    }

    /** Карточка на экране команды: что игрок сейчас собирает. */
    private static works.repka.ryscore.team.TeamCards.Card goalsCard() {
        java.util.List<works.repka.rysindex.runtime.Board.Goal> goals = works.repka.rysindex.runtime.Board.goals();
        if (goals.isEmpty()) return null;
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(3, goals.size()); i++) {
            var goal = goals.get(i);
            long have = Math.min(goal.amount, InventoryView.count(goal.stack));
            lines.add(net.minecraft.network.chat.Component.literal(goal.stack.name().getString() + ": " + have + "/" + goal.amount));
        }
        var first = goals.get(0);
        return new works.repka.ryscore.team.TeamCards.Card(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("rysindex", "scope"),
            net.minecraft.network.chat.Component.translatable("rysindex.goals"), lines,
            net.minecraft.network.chat.Component.translatable("rysindex.goals.tree"), () -> works.repka.rysindex.ui.TreeScreen.openGoal(first), false);
    }

    // --- данные ---

    public static void onRecipesUpdated() {
        recipesSeen = true;
        scheduleIndex();
    }

    public static void onTagsUpdated() {
        tagsSeen = true;
        scheduleIndex();
    }

    private static void scheduleIndex() {
        // рецепты и теги приходят отдельными пакетами: ждём оба, но не дольше десяти секунд.
        // При входе в большую сборку рецепты приходят на несколько секунд позже тегов, и при ожидании в секунду
        // индекс строился дважды подряд (журнал сборки RepYS: 6,3 с по одним тегам, затем 3,5 с с рецептами)
        indexDelay = recipesSeen && tagsSeen ? 2 : 200;
    }

    /**
     * Общие кеши, которые держат рецепты, мост JEI и снимок: при выходе из мира и при остановке JEI их отпускаем,
     * иначе старый рантайм висит в памяти до следующего дерева или линзы.
     */
    public static void releaseCaches() {
        works.repka.rysindex.runtime.CraftTree.clearShared();
        works.repka.rysindex.ui.Lens.clear();
        works.repka.rysindex.runtime.Operators.clearMemo();
        works.repka.rysindex.runtime.Board.releaseRecipes();
        Bookmarks.releaseRecipes();
    }

    public static void onLogout() {
        recipesSeen = tagsSeen = false;
        indexDelay = -1;
        Indexer.clear();
        releaseCaches();
        works.repka.rysindex.ui.TreeScreen.clearRoutes();
        Bookmarks.reset();
        works.repka.rysindex.runtime.RecipeDefaults.reset();
        works.repka.rysindex.runtime.LootSource.clear();
        works.repka.rysindex.runtime.OreSource.clear();
        works.repka.rysindex.runtime.Board.reset();
        works.repka.rysindex.ui.RecipeScreen.clearTabs();
        works.repka.rysindex.runtime.Stages.reset();
        works.repka.rysindex.runtime.Stations.reset();
        works.repka.rysindex.runtime.Storages.reset();
        works.repka.rysindex.runtime.Ae2Terminal.reset();
        Overlay.forgetWorld();
    }

    public static void onResourceReload(ResourceManager manager) {
        works.repka.rysindex.content.JsonLayout.reload(manager);
        works.repka.rysindex.runtime.Groups.reload(manager);
        works.repka.rysindex.runtime.Stages.reload(manager);
        works.repka.rysindex.content.HelpContent.reload(manager);
        works.repka.rysindex.content.RateGoals.reload(manager);
        works.repka.rysindex.runtime.RecipeDefaults.reload(manager);
        Indexer.invalidateLanguages();
        if (Minecraft.getInstance().level != null) indexDelay = 2;
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            Indexer.reopen();
            return;
        }
        InventoryView.tick();
        works.repka.rysindex.runtime.Storages.tick();
        works.repka.rysindex.runtime.Stations.tick();
        works.repka.rysindex.runtime.Board.tick();
        works.repka.rysindex.runtime.Stages.tick();
        works.repka.rysindex.runtime.SearchService.warmTooltips();
        if (indexDelay >= 0 && --indexDelay < 0) {
            recipesSeen = tagsSeen = false;
            Indexer.request("data refresh");
        }
        if (Indexer.state() == Indexer.State.IDLE && indexDelay < 0 && mc.player != null) {
            // на случай, если события пришли до входа в мир
            Indexer.request("world join");
        }
    }

    // --- экран ---

    private static int uiMouseX() {
        return (int) Math.floor(UiScale.mouseX());
    }

    private static int uiMouseY() {
        return (int) Math.floor(UiScale.mouseY());
    }

    private static boolean container(Screen screen) {
        return screen instanceof AbstractContainerScreen<?>;
    }

    /** Панели в этом кадре уже нарисованы на событии фона контейнера. */
    private static boolean panelsDrawn;

    public static void renderContainerBackground(Screen screen, GuiGraphics g, int mx, int my, float partialTick) {
        if (!container(screen)) return;
        panelsDrawn = true;
        // чужое окно может оставить включённую обрезку или прозрачный цвет (контроллер Modular Machinery
        // рисует всё окно внутри renderBackground): тогда панели не видны, хотя мышь по ним работает
        // состояние берётся из GlStateManager (Scissor): запрос к драйверу в каждом кадре ждёт его очередь команд
        boolean scissor;
        int[] box;
        if (Scissor.tracked()) {
            scissor = Scissor.enabled();
            box = Scissor.box();
        } else {
            scissor = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            box = new int[4];
            if (scissor) org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_SCISSOR_BOX, box);
        }
        float[] color = com.mojang.blaze3d.systems.RenderSystem.getShaderColor().clone();
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.disableScissor();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        try {
            UiScale.render(g, scaled -> Overlay.renderBackground(screen, scaled, uiMouseX(), uiMouseY(), partialTick));
        } finally {
            g.flush();
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            if (scissor) com.mojang.blaze3d.systems.RenderSystem.enableScissor(box[0], box[1], box[2], box[3]);
        }
    }

    /** Экран чужого мода: не инвентарь и не наш собственный (квесты, справочники). */
    private static boolean foreign(Screen screen) {
        return screen != null && !container(screen) && !screen.getClass().getName().startsWith("works.repka.rysindex.");
    }

    public static void renderScreenPost(Screen screen, GuiGraphics g, int mx, int my, float partialTick) {
        boolean drawn = panelsDrawn;
        panelsDrawn = false;
        // окно, которое не шлёт событие фона (контроллер Modular Machinery переопределяет render целиком):
        // панели рисуются в конце кадра, иначе они невидимы, а мышь натыкается на прошлую раскладку
        if (container(screen) && !drawn) renderContainerBackground(screen, g, mx, my, partialTick);
        panelsDrawn = false;
        if (container(screen)) {
            Overlay.renderContainerMarks(screen, g);
            UiScale.render(g, scaled -> works.repka.rysindex.ui.TooltipWidth.ours(() -> {
                Overlay.renderTop(screen, scaled, uiMouseX(), uiMouseY(), partialTick);
                works.repka.rysindex.ui.ClickAreas.renderTooltip(screen, scaled, uiMouseX(), uiMouseY());
            }));
        } else if (foreign(screen)) {
            UiScale.render(g, scaled -> works.repka.rysindex.ui.TooltipWidth.ours(
                () -> Overlay.renderForeign(screen, scaled, uiMouseX(), uiMouseY())));
        }
    }

    public static boolean mouseClicked(Screen screen, double mx, double my, int button) {
        if (!container(screen)) return false;
        // стрелка печи или машины открывает её рецепты, как в JEI
        boolean ours = Overlay.mouseClicked(screen, UiScale.fromGui(mx), UiScale.fromGui(my), button)
            || works.repka.rysindex.ui.ClickAreas.click(screen, mx, my, button);
        if (ours) PRESSES.press(button, screen);
        return ours;
    }

    public static boolean mouseReleased(Screen screen, double mx, double my, int button) {
        boolean pairedWithOurPress = PRESSES.release(button, screen);
        boolean ours = container(screen) && Overlay.mouseReleased(screen, UiScale.fromGui(mx), UiScale.fromGui(my), button);
        // отпускание после нашего нажатия окну не отдаём: иначе выданный в режиме читов предмет на курсоре
        // окно-контейнер выбрасывает как клик мимо окна (AbstractContainerScreen.mouseReleased, слот -999)
        return ours || pairedWithOurPress;
    }

    public static boolean mouseDragged(Screen screen, double mx, double my, int button) {
        return container(screen) && Overlay.mouseDragged(screen, UiScale.fromGui(mx), UiScale.fromGui(my), button);
    }

    public static boolean mouseScrolled(Screen screen, double mx, double my, double delta) {
        return container(screen) && Overlay.mouseScrolled(screen, UiScale.fromGui(mx), UiScale.fromGui(my), delta);
    }

    public static boolean keyPressed(Screen screen, int key, int scan, int mods) {
        if (container(screen)) return Overlay.keyPressed(screen, key, scan, mods);
        return foreign(screen) && Overlay.foreignKey(screen, key, scan);
    }

    public static boolean charTyped(Screen screen, char c, int mods) {
        return container(screen) && Overlay.charTyped(screen, c, mods);
    }

    public static void onScreenClosing(Screen screen) {
        if (container(screen) && !(Minecraft.getInstance().screen instanceof RecipeScreen)) Overlay.onScreenClosed();
    }

    public static boolean suppressTooltip() {
        return Lens.suppressTooltip();
    }

    /** Сжать ли боковую колонку эффектов зелий, чтобы она не спорила с панелью списка. */
    public static boolean compactEffects(Screen screen) {
        return Overlay.active(screen);
    }

    // --- мир ---

    public static void renderHud(GuiGraphics g, float partialTick) {
        UiScale.render(g, scaled -> {
            works.repka.rysindex.runtime.Board.renderHud(scaled);
            Lens.renderHud(scaled, partialTick);
        });
    }

    public static boolean onWorldKey(int key, int scan) {
        return Lens.onWorldKey(key, scan);
    }
}
