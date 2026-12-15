package org.statistics.frequentist.hypothesis.unitroot;

/**
 * Termes déterministes de la régression de Dickey-Fuller (ou de cointégration).
 * Chaque cas a sa propre distribution sous H0.
 */
public enum DeterministicTerms {
    /** Ni constante ni tendance : la série revient vers 0. */
    NONE,
    /** Constante : la série revient vers une moyenne non nulle. */
    CONSTANT,
    /** Constante et tendance linéaire : la série revient vers une droite. */
    CONSTANT_AND_TREND
}
