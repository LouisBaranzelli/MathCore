package org.common;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.filter.DenyAllFilter;

/**
 * Coupe tous les logs de l'application, erreurs comprises, jusqu'à {@link #close()}. À ouvrir dans un try-with-resources,
 * pour les rétablir même après une exception. Les niveaux configurés dans log4j2.xml ne sont pas modifiés.
 */
public final class MutedLogs implements AutoCloseable {

    private final LoggerContext context = (LoggerContext) LogManager.getContext(false);
    private final Filter filter = DenyAllFilter.newBuilder().build();

    public MutedLogs() {
        context.addFilter(filter);
    }

    @Override
    public void close() {
        context.removeFilter(filter);
    }
}
