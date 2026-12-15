package org.statistics.frequentist.hypothesis.unitroot;

import org.statistics.distributions.monovariate.continuous.NormalDistribution;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Distribution approchée, sous H0 (racine unitaire), de la statistique τ des tests de
 * Dickey-Fuller augmenté (N = 1) et de cointégration d'Engle-Granger (N ≥ 2).
 * <p>
 * La loi de τ n'a pas de forme fermée. MacKinnon l'a obtenue par simulation et ajustée par :
 * <ul>
 *   <li>p-value (1994) : P(τ ≤ t) = Φ(γ0 + γ1·t + γ2·t² [+ γ3·t³]), asymptotique ;</li>
 *   <li>valeur critique (2010) : c(T) = β∞ + β1/T + β2/T² + β3/T³.</li>
 * </ul>
 * Test unilatéral à gauche : la p-value vaut {@link #cdf(double)}.
 * <p>
 * Coefficients repris de statsmodels ({@code statsmodels/tsa/adfvalues.py}), qui cite
 * MacKinnon (1994), JBES 12(2) 167-176, et MacKinnon (2010), Queen's University WP 1227.
 * <p>
 * N'implémente pas {@code ContinuousDistribution} : MacKinnon ne fournit ni densité ni quantile
 * continu, seulement une fonction de répartition approchée et trois quantiles tabulés.
 */
public final class MacKinnonDistribution {

    private static final Logger log = LoggerFactory.getLogger(MacKinnonDistribution.class);
    private static final String LOG_TAG = "[MACKINNON DISTRIBUTION]";

    /** Nombre maximal de séries I(1) couvert par les tables de p-values de 1994. */
    public static final int MAX_SERIES_COUNT = 6;

    private static final NormalDistribution STANDARD_NORMAL = new NormalDistribution(0.0, 1.0);

    // Indexation des tables : [DeterministicTerms.ordinal()][N - 1].

    /** Frontière entre queue gauche (polynôme de degré 2) et reste de la loi (degré 3). */
    private static final double[][] TAU_STAR = {
            {-1.04, -1.53, -2.68, -3.09, -3.07, -3.77},
            {-1.61, -2.62, -3.13, -3.47, -3.78, -3.93},
            {-2.89, -3.19, -3.50, -3.65, -3.80, -4.36}
    };

    /** En dessous : p-value = 0. */
    private static final double[][] TAU_MIN = {
            {-19.04, -19.62, -21.21, -23.25, -21.63, -25.74},
            {-18.83, -18.86, -23.48, -28.07, -25.96, -23.27},
            {-16.18, -21.15, -25.37, -26.63, -26.53, -26.18}
    };

    /** Au-dessus : p-value = 1. */
    private static final double[][] TAU_MAX = {
            {Double.POSITIVE_INFINITY, 1.51, 0.86, 0.88, 1.05, 1.24},
            {2.74, 0.92, 0.55, 0.61, 0.79, 1.00},
            {0.70, 0.63, 0.71, 0.93, 1.19, 1.42}
    };

    /** Queue gauche, coefficients γ0, γ1, γ2 (γ2 déjà multiplié par 1e-2). */
    private static final double[][][] SMALL_P = {
            {
                    {0.6344, 1.2378, 3.2496e-2},
                    {1.9129, 1.3857, 3.5322e-2},
                    {2.7648, 1.4502, 3.4186e-2},
                    {3.4336, 1.4835, 3.1900e-2},
                    {4.0999, 1.5533, 3.5900e-2},
                    {4.5388, 1.5344, 2.9807e-2}
            },
            {
                    {2.1659, 1.4412, 3.8269e-2},
                    {2.9200, 1.5012, 3.9796e-2},
                    {3.4699, 1.4856, 3.1640e-2},
                    {3.9673, 1.4777, 2.6315e-2},
                    {4.5509, 1.5338, 2.9545e-2},
                    {5.1399, 1.6036, 3.4445e-2}
            },
            {
                    {3.2512, 1.6047, 4.9588e-2},
                    {3.6646, 1.5419, 3.6448e-2},
                    {4.0983, 1.5173, 2.9898e-2},
                    {4.5844, 1.5338, 2.8796e-2},
                    {5.0722, 1.5634, 2.9472e-2},
                    {5.5300, 1.5914, 3.0392e-2}
            }
    };

    /** Reste de la loi, coefficients γ0..γ3 (échelles 1, 1e-1, 1e-1, 1e-2 déjà appliquées). */
    private static final double[][][] LARGE_P = {
            {
                    {0.4797, 0.93557, -0.06999, 3.3066e-2},
                    {1.5578, 0.85580, -0.20830, -3.3549e-2},
                    {2.2268, 0.68093, -0.32362, -5.4448e-2},
                    {2.7654, 0.64502, -0.30811, -4.4946e-2},
                    {3.2684, 0.68051, -0.26778, -3.4972e-2},
                    {3.7268, 0.71670, -0.23648, -2.8288e-2}
            },
            {
                    {1.7339, 0.93202, -0.12745, -1.0368e-2},
                    {2.1945, 0.64695, -0.29198, -4.2377e-2},
                    {2.5893, 0.45168, -0.36529, -5.0074e-2},
                    {3.0387, 0.45452, -0.33666, -4.1921e-2},
                    {3.5049, 0.52098, -0.29158, -3.3468e-2},
                    {3.9489, 0.58933, -0.25359, -2.7210e-2}
            },
            {
                    {2.5261, 0.61654, -0.37956, -6.0285e-2},
                    {2.8500, 0.52720, -0.36622, -5.1695e-2},
                    {3.2210, 0.52550, -0.32685, -4.1501e-2},
                    {3.6520, 0.59758, -0.27483, -3.2081e-2},
                    {4.0712, 0.66428, -0.23464, -2.5460e-2},
                    {4.4735, 0.71757, -0.20681, -2.1196e-2}
            }
    };

    /**
     * Valeurs critiques 2010 : [terms][N - 1][niveau 1 %, 5 %, 10 %][β∞, β1, β2, β3].
     * Sans constante, MacKinnon ne donne que N = 1.
     */
    private static final double[][][][] CRITICAL = {
            {
                    {{-2.56574, -2.2358, -3.627, 0}, {-1.94100, -0.2686, -3.365, 31.223}, {-1.61682, 0.2656, -2.714, 25.364}}
            },
            {
                    {{-3.43035, -6.5393, -16.786, -79.433}, {-2.86154, -2.8903, -4.234, -40.040}, {-2.56677, -1.5384, -2.809, 0}},
                    {{-3.89644, -10.9519, -33.527, 0}, {-3.33613, -6.1101, -6.823, 0}, {-3.04445, -4.2412, -2.720, 0}},
                    {{-4.29374, -14.4354, -33.195, 47.433}, {-3.74066, -8.5632, -10.852, 27.982}, {-3.45218, -6.2143, -3.718, 0}},
                    {{-4.64332, -18.1031, -37.972, 0}, {-4.09600, -11.2349, -11.175, 0}, {-3.81020, -8.3931, -4.137, 0}},
                    {{-4.95756, -21.8883, -45.142, 0}, {-4.41519, -14.0405, -12.575, 0}, {-4.13157, -10.7417, -3.784, 0}},
                    {{-5.24568, -25.6688, -57.737, 88.639}, {-4.70693, -16.9178, -17.492, 60.007}, {-4.42501, -13.1875, -5.104, 27.877}}
            },
            {
                    {{-3.95877, -9.0531, -28.428, -134.155}, {-3.41049, -4.3904, -9.036, -45.374}, {-3.12705, -2.5856, -3.925, -22.380}},
                    {{-4.32762, -15.4387, -35.679, 0}, {-3.78057, -9.5106, -12.074, 0}, {-3.49631, -7.0815, -7.538, 21.892}},
                    {{-4.66305, -18.7688, -49.793, 104.244}, {-4.11890, -11.8922, -19.031, 77.332}, {-3.83511, -9.0723, -8.504, 35.403}},
                    {{-4.96940, -22.4694, -52.599, 51.314}, {-4.42871, -14.5876, -18.228, 39.647}, {-4.14633, -11.2500, -9.873, 54.109}},
                    {{-5.25276, -26.2183, -59.631, 50.646}, {-4.71537, -17.3569, -22.660, 91.359}, {-4.43422, -13.6078, -10.238, 76.781}},
                    {{-5.51727, -29.9760, -75.222, 202.253}, {-4.98228, -20.3050, -25.224, 132.030}, {-4.70233, -16.1253, -9.836, 94.272}}
            }
    };

    private final DeterministicTerms terms;
    private final int seriesCount;

    /**
     * @param terms       termes déterministes de la régression testée
     * @param seriesCount nombre de séries I(1) : 1 pour l'ADF, 2 pour une paire en Engle-Granger
     */
    public MacKinnonDistribution(DeterministicTerms terms, int seriesCount) {
        if (terms == null) {
            log.error("{} invalidArgument reason=nullTerms", LOG_TAG);
            throw new NullPointerException("terms must not be null");
        }
        if (seriesCount < 1 || seriesCount > MAX_SERIES_COUNT) {
            log.error("{} invalidArgument reason=seriesCountOutOfRange seriesCount={} max={}", LOG_TAG, seriesCount, MAX_SERIES_COUNT);
            throw new IllegalArgumentException("seriesCount must be in [1, " + MAX_SERIES_COUNT + "]");
        }
        this.terms = terms;
        this.seriesCount = seriesCount;
    }

    public DeterministicTerms getTerms() {
        return terms;
    }

    public int getSeriesCount() {
        return seriesCount;
    }

    /** P(τ ≤ tau) sous H0, approximation asymptotique de MacKinnon (1994). C'est la p-value du test. */
    public double cdf(double tau) {
        if (Double.isNaN(tau)) {
            log.error("{} invalidArgument reason=nanStatistic", LOG_TAG);
            throw new IllegalArgumentException("tau must not be NaN");
        }
        int t = terms.ordinal();
        int n = seriesCount - 1;
        if (tau > TAU_MAX[t][n]) {
            return 1.0;
        }
        if (tau < TAU_MIN[t][n]) {
            return 0.0;
        }
        double[] coefficients = tau <= TAU_STAR[t][n] ? SMALL_P[t][n] : LARGE_P[t][n];
        return STANDARD_NORMAL.cdf(polynomial(coefficients, tau));
    }

    /** Valeur critique asymptotique (T → ∞). */
    public double criticalValue(CriticalLevel level) {
        return criticalCoefficients(level)[0];
    }

    /** Valeur critique corrigée pour un échantillon de taille {@code sampleSize}. */
    public double criticalValue(CriticalLevel level, int sampleSize) {
        if (sampleSize <= 0) {
            log.error("{} invalidArgument reason=nonPositiveSampleSize sampleSize={}", LOG_TAG, sampleSize);
            throw new IllegalArgumentException("sampleSize must be strictly positive");
        }
        return polynomial(criticalCoefficients(level), 1.0 / sampleSize);
    }

    private double[] criticalCoefficients(CriticalLevel level) {
        if (level == null) {
            log.error("{} invalidArgument reason=nullLevel", LOG_TAG);
            throw new NullPointerException("level must not be null");
        }
        double[][][] table = CRITICAL[terms.ordinal()];
        if (seriesCount > table.length) {
            log.error("{} unsupportedCase terms={} seriesCount={}", LOG_TAG, terms, seriesCount);
            throw new UnsupportedOperationException("No critical values for " + terms + " with seriesCount=" + seriesCount);
        }
        return table[seriesCount - 1][level.ordinal()];
    }

    /** Évalue c0 + c1·x + c2·x² + … par Horner. */
    private static double polynomial(double[] coefficients, double x) {
        double result = 0.0;
        for (int i = coefficients.length - 1; i >= 0; i--) {
            result = result * x + coefficients[i];
        }
        return result;
    }
}
