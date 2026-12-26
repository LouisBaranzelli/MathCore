package org.fin.context;

import org.series.timegrid.SliceTimeGrid;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;

import java.util.List;

/** Façon de réunir les dates attendues de chaque instrument en une seule grille. */
public enum CommonGridMode {

    /** Seulement les dates où tous les instruments cotent. Adapté à la comparaison de prix entre instruments (paires). */
    INTERSECTION {
        @Override
        TimeGrid merge(List<TimeGrid> grids) {
            return TimeGridFactory.intersection(grids);
        }
    },

    /**
     * Toutes les dates où au moins un instrument cote. Prévu pour des pays du même fuseau : les dates où un instrument ne
     * cote pas sont complétées par l'imputation et comptent dans le seuil de {@link FullDataContext}. Avec des fuseaux
     * différents, ce seuil est vite dépassé en intraday (Paris et Londres : 1 heure sur 10 chacun) ; l'appelant peut le
     * relever en connaissance de cause.
     * <p>
     * La grille commence quand chaque instrument a eu sa première date : avant, il n'a aucun prix à reprendre.
     */
    UNION {
        @Override
        TimeGrid merge(List<TimeGrid> grids) {
            TimeGrid union = TimeGridFactory.union(grids);
            long start = grids.stream().mapToLong(grid -> grid.getTimeStamp(0)).max().orElseThrow();
            return SliceTimeGrid.between(union, start, union.getTimeStamp(union.size() - 1));
        }
    };

    abstract TimeGrid merge(List<TimeGrid> grids);
}
