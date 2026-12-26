package org.series.timegrid;

public interface TimeGrid {

    int size();

    long getTimeStamp(int index);

    /**
     * Index de la dernière date inférieure ou égale à {@code timestamp}, ou -1 si toutes les dates lui sont
     * postérieures. La date trouvée n'est égale à {@code timestamp} que si celui-ci appartient à la grille.
     */
    int floorIndex(long timestamp);

}
