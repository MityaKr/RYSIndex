package works.repka.rysindex.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import works.repka.rysindex.model.RecipeView;
import works.repka.rysindex.runtime.Lookup.Group;

/** Что автотест читает из карточки рецептов. Стоит в её пакете, в боевой jar не идёт ({@code autotestClasses} в build.gradle). */
public final class AutoTestRecipeScreen {
    private AutoTestRecipeScreen() {}

    /** Строка категории последнего кадра (счётчик, название, «+N», значки станций). */
    public record Strip(String pager, String title, int titleX, int titleY, int[] chip, List<int[]> stations) {}

    public static Strip strip(RecipeScreen rs) {
        List<int[]> spots = new ArrayList<>();
        for (RecipeScreen.StationSpot s : rs.stations) spots.add(new int[] {s.x(), s.y(), s.size()});
        return new Strip(rs.pagerText(rs.group().recipes().size()), rs.stripTitle, rs.stripTitleAt[0], rs.stripTitleAt[1], rs.stationsChip.clone(), spots);
    }

    /** Открытый раздел, рецептов в каждом разделе, есть ли сведения JEI вне «Справки». */
    public record Sections(String current, Map<String, Integer> counts, boolean infoOutsideHelp, List<RecipeView> help) {}

    public static Sections sections(RecipeScreen rs) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        boolean stray = false;
        for (RecipeScreen.Section s : RecipeScreen.Section.values()) {
            counts.put(s.name().toLowerCase(Locale.ROOT), RecipeScreen.total(rs.nav.sections.get(s)));
            if (s == RecipeScreen.Section.HELP) continue;
            for (Group g : rs.nav.sections.get(s)) {
                String path = g.category().id.getPath();
                stray |= path.equals("information") || path.equals("info");
                for (RecipeView r : g.recipes()) stray |= r.getClass().getSimpleName().equals("JeiInfoView");
            }
        }
        List<RecipeView> help = new ArrayList<>();
        for (Group g : rs.nav.sections.get(RecipeScreen.Section.HELP)) help.addAll(g.recipes());
        return new Sections(rs.nav.section.name().toLowerCase(Locale.ROOT), counts, stray, help);
    }

    /** Чипы, раскрытый список и его строки последнего кадра. */
    public record Links(List<String> chips, List<int[]> chipRects, int open, int[] box, List<String> rows, List<int[]> rowRects) {}

    public static Links links(RecipeScreen rs) {
        List<String> labels = new ArrayList<>();
        List<int[]> rects = new ArrayList<>();
        for (int i = 0; i < rs.mentions.size(); i++) {
            labels.add(rs.mentions.get(i).mentions().label().getString());
            rects.add(i < rs.chipAt.length && rs.chipAt[i] != null ? rs.chipAt[i].clone() : null);
        }
        List<String> rows = new ArrayList<>();
        List<int[]> rowRects = new ArrayList<>();
        for (RecipeScreen.MentionSpot s : rs.mentionSpots) {
            rows.add(s.mention().title().getString());
            rowRects.add(new int[] {s.x(), s.y(), s.w(), s.h()});
        }
        return new Links(labels, rects, rs.mentionsOpen, rs.mentionsBox.clone(), rows, rowRects);
    }
}
