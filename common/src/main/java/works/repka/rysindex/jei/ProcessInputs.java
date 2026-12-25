package works.repka.rysindex.jei;

import java.util.Collection;

/**
 * Берёт ли процесс RYSMachines хоть что-то. Темп ({@code RateSource}) называет только предметы, жидкости, энергию и
 * вращение: о мане, источнике и ауре он молчит, и цель на мане неотличима от цикла совсем без входов (обломок отдаёт
 * чертёж один раз). Поэтому читаем сам объект рецепта: {@code ProcessView.proc()}, у него {@code ins} и {@code def.demand()}.
 * Чужой или изменившийся объект отвечает «нет»: такой рецепт без входов остаётся скрытым.
 */
final class ProcessInputs {
    private ProcessInputs() {}

    static boolean any(Object recipe) {
        try {
            Object proc = recipe.getClass().getMethod("proc").invoke(recipe);
            Object def = proc.getClass().getField("def").get(proc);
            // цель с нормой
            if (def.getClass().getMethod("demand").invoke(def) != null) return true;
            for (Object in : (Collection<?>) proc.getClass().getField("ins").get(proc)) {
                if (!(boolean) in.getClass().getMethod("optional").invoke(in)) return true;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // не процесс RYSMachines
        }
        return false;
    }
}
