package org.math.common;

import org.slf4j.Logger;

import java.util.function.Supplier;

public final class PerformanceMonitor {

    private PerformanceMonitor() {
        // Empêche l'instanciation
    }

    /**
     * Mesure et log le temps d'exécution d'une tâche retournant un résultat.
     *
     * @param log       Le logger SLF4J de la classe appelante
     * @param logTag    Le LOG_TAG de la classe appelante
     * @param operation Le nom de l'opération, en camelCase
     * @param task      La tâche à exécuter (exprimée sous forme de lambda)
     * @param <T>       Le type de retour
     * @return Le résultat de la tâche
     */
    public static <T> T measure(Logger log, String logTag, String operation, Supplier<T> task) {
        long startTime = System.nanoTime();
        T result;
        try {
            result = task.get();
        } finally {
            long durationMs = (System.nanoTime() - startTime) / 1_000_000;
            log.debug("{} performanceMeasured operation={} durationMs={}", logTag, operation, durationMs);
        }
        return result;
    }

    /**
     * Mesure et log le temps d'exécution d'une tâche ne retournant rien (void).
     *
     * @param log       Le logger SLF4J de la classe appelante
     * @param logTag    Le LOG_TAG de la classe appelante
     * @param operation Le nom de l'opération, en camelCase
     * @param task      La tâche à exécuter
     */
    public static void measure(Logger log, String logTag, String operation, Runnable task) {
        measure(log, logTag, operation, () -> {
            task.run();
            return null;
        });
    }
}