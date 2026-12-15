package org.statistics.frequentist.hypothesis.unitroot;

/** Seuils tabulés par MacKinnon (2010). */
public enum CriticalLevel {
    ONE_PERCENT(0.01),
    FIVE_PERCENT(0.05),
    TEN_PERCENT(0.10);

    private final double alpha;

    CriticalLevel(double alpha) {
        this.alpha = alpha;
    }

    public double alpha() {
        return alpha;
    }
}
