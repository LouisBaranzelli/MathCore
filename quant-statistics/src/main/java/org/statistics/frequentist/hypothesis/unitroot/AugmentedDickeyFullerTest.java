package org.statistics.frequentist.hypothesis.unitroot;

import org.math.matrix.Matrix;
import org.math.matrix.MatrixFactory;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.frequentist.estimator.parametric.model.linear.MultipleLinearLeastSquaresEstimator;
import org.statistics.frequentist.estimator.parametric.model.linear.MultipleLinearRegressionResult;
import org.statistics.frequentist.hypothesis.HypothesisTestResult;
import org.statistics.frequentist.modelselection.InformationCriterion;
import org.statistics.timeseries.LaggedDesign;

import java.util.ArrayList;
import java.util.List;

/**
 * Test de Dickey-Fuller augmenté (ADF) : la série a-t-elle une racine unitaire ?
 * <p>
 * H0 : racine unitaire (marche aléatoire, pas de retour à la moyenne).
 * H1 : série stationnaire. Test unilatéral à gauche : rejeter H0 prouve le retour à la moyenne,
 * ne pas rejeter ne prouve pas la racine unitaire (puissance faible si φ est proche de 1).
 * <p>
 * Régression OLS, colonnes dans cet ordre :
 * <pre>
 * Δs(t) = [c] + [δ·t] + γ·s(t−1) + Σ θi·Δs(t−i) + ε(t),   i = 1..lags
 * </pre>
 * γ = φ − 1 ; τ = γ̂ / se(γ̂) suit sous H0 la loi de Dickey-Fuller, pas une Student :
 * la p-value vient de {@link MacKinnonDistribution}.
 * <p>
 * Choix des termes ({@link DeterministicTerms}) : selon ce vers quoi la série doit revenir
 * (0, un niveau fixe, une droite), pas d'après l'allure des données. Défaut sûr : CONSTANT.
 * <p>
 * {@code seriesCount} : 1 pour une série seule ; N pour les résidus d'une régression de cointégration
 * à N séries (Engle-Granger), où β estimé sur les mêmes données impose des seuils plus sévères.
 * <p>
 * Retards automatiques : borne de Schwert {@link #maxLag}, puis le p qui minimise AIC ou BIC,
 * comparé sur les mêmes lignes. Équivalent à statsmodels {@code adfuller(autolag="AIC"|"BIC")}.
 * Les p-values de MacKinnon supposent p fixé à l'avance : choisir p sur les données ajoute un léger
 * biais de pré-test, admis en pratique.
 */
public final class AugmentedDickeyFullerTest {

    private static final Logger log = LoggerFactory.getLogger(AugmentedDickeyFullerTest.class);
    private static final String LOG_TAG = "[AUGMENTED DICKEY FULLER]";

    private final MultipleLinearLeastSquaresEstimator estimator = new MultipleLinearLeastSquaresEstimator();

    /**
     * Borne supérieure des retards (Schwert 1989, arrondi supérieur comme statsmodels) :
     * ⌈12·(T/100)^¼⌉, réduite pour garder au moins un degré de liberté avec p_max retards.
     *
     * @param size  longueur T de la série
     * @param terms termes déterministes de la régression
     */
    public static int maxLag(int size, DeterministicTerms terms) {
        if (terms == null) {
            log.error("{} invalidArgument reason=nullTerms", LOG_TAG);
            throw new NullPointerException("terms must not be null");
        }
        int schwert = (int) Math.ceil(12.0 * Math.pow(size / 100.0, 0.25));
        // n = T − 1 − p lignes doivent dépasser k = termes + 1 + p colonnes.
        int degreesOfFreedomBound = Math.floorDiv(size - 3 - deterministicColumnCount(terms), 2);
        int maxLag = Math.min(schwert, degreesOfFreedomBound);
        if (maxLag < 0) {
            log.error("{} invalidArgument reason=seriesTooShort size={} terms={}", LOG_TAG, size, terms);
            throw new IllegalArgumentException("series too short for terms " + terms + ": " + size + " values");
        }
        return maxLag;
    }

    /**
     * Lance l'ADF en choisissant le nombre de retards par critère d'information.
     *
     * @param series      série testée, T valeurs finies
     * @param terms       termes déterministes de la régression
     * @param criterion   AIC (plus de retards) ou BIC (plus parcimonieux)
     * @param seriesCount nombre de séries I(1) sous-jacentes, de 1 à {@value MacKinnonDistribution#MAX_SERIES_COUNT}
     */
    public AdfResult test(Vector series, DeterministicTerms terms, InformationCriterion criterion, int seriesCount) {
        return test(series, terms, criterion, new MacKinnonDistribution(terms, seriesCount));
    }

    /**
     * Lance l'ADF en choisissant le nombre de retards par critère d'information.
     * <ol>
     *   <li>p_max = {@link #maxLag}.</li>
     *   <li>Régressions p = 0..p_max sur les mêmes n = T − 1 − p_max lignes, pour des critères comparables.</li>
     *   <li>p retenu = critère minimal (le plus petit p en cas d'égalité).</li>
     *   <li>Ré-estimation avec ce p sur tout l'échantillon disponible (T − 1 − p lignes).</li>
     * </ol>
     *
     * @param series       série testée, T valeurs finies
     * @param terms        termes déterministes ajoutés à la régression ADF
     * @param criterion    AIC (plus de retards) ou BIC (plus parcimonieux)
     * @param distribution loi de τ sous H0, qui fournit la p-value
     */
    public AdfResult test(Vector series, DeterministicTerms terms, InformationCriterion criterion,
                          MacKinnonDistribution distribution) {
        log.trace("{} autoLagStart size={} terms={} criterion={}", LOG_TAG,
                series == null ? null : series.size(), terms, criterion);
        if (criterion == null) {
            log.error("{} invalidArgument reason=nullCriterion", LOG_TAG);
            throw new NullPointerException("criterion must not be null");
        }
        if (distribution == null) {
            log.error("{} invalidArgument reason=nullDistribution", LOG_TAG);
            throw new NullPointerException("distribution must not be null");
        }
        validate(series, terms, 0);

        int maxLag = maxLag(series.size(), terms);
        int rowCount = series.size() - 1 - maxLag;
        Vector differences = LaggedDesign.difference(series);
        int bestLag = 0;
        double bestValue = Double.POSITIVE_INFINITY;
        for (int lags = 0; lags <= maxLag; lags++) {
            MultipleLinearRegressionResult regression = fit(series, differences, terms, lags, rowCount);
            int parameterCount = deterministicColumnCount(terms) + 1 + lags;
            double value = criterion.compute(regression.logLikelihood(), parameterCount, rowCount);
            if (value < bestValue) {
                bestValue = value;
                bestLag = lags;
            }
        }
        log.debug("{} lagSelected criterion={} lags={} maxLag={} value={}", LOG_TAG, criterion, bestLag, maxLag, bestValue);
        return test(series, terms, bestLag, distribution);
    }

    /**
     * Lance l'ADF avec un nombre de retards fixé.
     *
     * @param series      série testée, T valeurs finies
     * @param terms       termes déterministes de la régression
     * @param lags        nombre de retards Δs(t−i), ≥ 0
     * @param seriesCount nombre de séries I(1) sous-jacentes, de 1 à {@value MacKinnonDistribution#MAX_SERIES_COUNT}
     */
    public AdfResult test(Vector series, DeterministicTerms terms, int lags, int seriesCount) {
        return test(series, terms, lags, new MacKinnonDistribution(terms, seriesCount));
    }

    /**
     * Lance l'ADF en séparant les termes de la régression de la loi de τ.
     * Sert quand les deux diffèrent : en Engle-Granger, les résidus sont déjà centrés
     * (régression sans constante) mais la loi est celle de la régression de cointégration
     * (constante, N séries).
     *
     * @param series       série testée, T valeurs finies
     * @param terms        termes déterministes ajoutés à la régression ADF
     * @param lags         nombre de retards Δs(t−i), ≥ 0
     * @param distribution loi de τ sous H0, qui fournit la p-value
     */
    public AdfResult test(Vector series, DeterministicTerms terms, int lags, MacKinnonDistribution distribution) {
        log.trace("{} testStart size={} terms={} lags={} distributionTerms={} seriesCount={}", LOG_TAG,
                series == null ? null : series.size(), terms, lags,
                distribution == null ? null : distribution.getTerms(),
                distribution == null ? null : distribution.getSeriesCount());
        if (distribution == null) {
            log.error("{} invalidArgument reason=nullDistribution", LOG_TAG);
            throw new NullPointerException("distribution must not be null");
        }
        validate(series, terms, lags);

        int deterministicCount = deterministicColumnCount(terms);
        int columnCount = deterministicCount + 1 + lags;
        int rowCount = series.size() - 1 - lags;
        if (rowCount <= columnCount) {
            log.error("{} invalidArgument reason=seriesTooShort size={} rows={} columns={}", LOG_TAG, series.size(), rowCount, columnCount);
            throw new IllegalArgumentException("series too short: " + series.size() + " values for " + columnCount + " regressors");
        }

        MultipleLinearRegressionResult regression = fit(series, LaggedDesign.difference(series), terms, lags, rowCount);
        double gamma = regression.coefficients().getValue(deterministicCount);
        double tau = gamma / regression.standardError(deterministicCount);
        if (!Double.isFinite(tau)) {
            log.error("{} degenerateRegression gamma={} tau={}", LOG_TAG, gamma, tau);
            throw new IllegalArgumentException("degenerate regression (constant series?): tau=" + tau);
        }
        double pValue = distribution.cdf(tau);

        AdfResult result = new AdfResult(new HypothesisTestResult(tau, pValue), gamma, lags, rowCount);
        log.info("{} testCompleted tau={} pValue={} gamma={} rows={}", LOG_TAG, tau, pValue, gamma, rowCount);
        return result;
    }

    /** Régression ADF à {@code lags} retards sur les {@code rowCount} derniers instants. */
    private MultipleLinearRegressionResult fit(Vector series, Vector differences, DeterministicTerms terms,
                                               int lags, int rowCount) {
        List<double[]> columns = new ArrayList<>();
        if (terms != DeterministicTerms.NONE) {
            columns.add(LaggedDesign.constant(rowCount));
        }
        if (terms == DeterministicTerms.CONSTANT_AND_TREND) {
            columns.add(LaggedDesign.trend(rowCount));
        }
        columns.add(LaggedDesign.lag(series, 1, rowCount));
        for (int i = 1; i <= lags; i++) {
            columns.add(LaggedDesign.lag(differences, i, rowCount));
        }
        Matrix x = MatrixFactory.fromColumns(columns.toArray(double[][]::new));
        Vector y = new ArrayVector(LaggedDesign.lag(differences, 0, rowCount));
        return estimator.fit(x, y);
    }

    private static void validate(Vector series, DeterministicTerms terms, int lags) {
        if (series == null) {
            log.error("{} invalidArgument reason=nullSeries", LOG_TAG);
            throw new NullPointerException("series must not be null");
        }
        if (terms == null) {
            log.error("{} invalidArgument reason=nullTerms", LOG_TAG);
            throw new NullPointerException("terms must not be null");
        }
        if (lags < 0) {
            log.error("{} invalidArgument reason=negativeLags lags={}", LOG_TAG, lags);
            throw new IllegalArgumentException("lags must be non-negative");
        }
        for (int i = 0; i < series.size(); i++) {
            if (!Double.isFinite(series.getValue(i))) {
                log.error("{} invalidArgument reason=nonFiniteValue index={}", LOG_TAG, i);
                throw new IllegalArgumentException("series contains a non-finite value at index " + i);
            }
        }
    }

    private static int deterministicColumnCount(DeterministicTerms terms) {
        return switch (terms) {
            case NONE -> 0;
            case CONSTANT -> 1;
            case CONSTANT_AND_TREND -> 2;
        };
    }
}
