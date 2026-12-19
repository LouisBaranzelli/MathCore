package org.statistics.frequentist.hypothesis.unitroot;

import org.math.vector.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.frequentist.estimator.parametric.model.linear.SimpleLinearLeastSquaresEstimator;
import org.statistics.frequentist.estimator.parametric.model.linear.SimpleLinearRegressionResult;
import org.statistics.frequentist.modelselection.InformationCriterion;

/**
 * Test de cointégration d'Engle-Granger entre deux séries.
 * <p>
 * H0 : pas de cointégration (les résidus ont une racine unitaire).
 * H1 : y − alpha − beta·x est stationnaire.
 * <ol>
 *   <li>OLS de y sur x avec constante : alpha, beta, résidus u.</li>
 *   <li>ADF sur u sans constante (u est centré par construction).</li>
 *   <li>P-value selon la loi de MacKinnon « constante, N = 2 » : beta étant estimé sur les mêmes
 *       données, les seuils sont plus sévères qu'en ADF simple (−3,34 au lieu de −2,86 à 5 %).</li>
 * </ol>
 * Le sens compte : régresser y sur x ne donne ni le même beta ni exactement la même statistique
 * que x sur y. Équivalent à statsmodels {@code coint(y, x, trend="c")}, avec {@code autolag=None}
 * (retards fixés) ou {@code autolag="aic"|"bic"} (retards choisis, voir {@link AugmentedDickeyFullerTest}).
 */
public final class EngleGrangerTest {

    private static final Logger log = LoggerFactory.getLogger(EngleGrangerTest.class);
    private static final String LOG_TAG = "[ENGLE GRANGER]";

    /** Loi de τ pour une régression de cointégration à deux séries, avec constante. */
    private static final MacKinnonDistribution PAIR_DISTRIBUTION = new MacKinnonDistribution(DeterministicTerms.CONSTANT, 2);

    private final SimpleLinearLeastSquaresEstimator estimator = new SimpleLinearLeastSquaresEstimator();
    private final AugmentedDickeyFullerTest adf = new AugmentedDickeyFullerTest();

    /**
     * @param y    série expliquée (jambe achetée en pairs trading)
     * @param x    série explicative (jambe de couverture), mêmes instants que y
     * @param lags nombre de retards de l'ADF sur les résidus, ≥ 0
     */
    public EngleGrangerResult test(Vector y, Vector x, int lags) {
        log.trace("{} testStart ySize={} xSize={} lags={}", LOG_TAG,
                y == null ? null : y.size(), x == null ? null : x.size(), lags);
        SimpleLinearRegressionResult ols = regress(y, x);
        return complete(ols, adf.test(ols.residuals(), DeterministicTerms.NONE, lags, PAIR_DISTRIBUTION));
    }

    /**
     * Variante où le nombre de retards de l'ADF sur les résidus est choisi par critère d'information
     * (borne de Schwert calculée sur la longueur des résidus). Le choix retenu est dans {@code adfResult().lags()}.
     *
     * @param y         série expliquée (jambe achetée en pairs trading)
     * @param x         série explicative (jambe de couverture), mêmes instants que y
     * @param criterion AIC (plus de retards) ou BIC (plus parcimonieux) ; peut changer la conclusion sur une paire limite
     */
    public EngleGrangerResult test(Vector y, Vector x, InformationCriterion criterion) {
        log.trace("{} testStart ySize={} xSize={} criterion={}", LOG_TAG,
                y == null ? null : y.size(), x == null ? null : x.size(), criterion);
        SimpleLinearRegressionResult ols = regress(y, x);
        return complete(ols, adf.test(ols.residuals(), DeterministicTerms.NONE, criterion, PAIR_DISTRIBUTION));
    }

    private SimpleLinearRegressionResult regress(Vector y, Vector x) {
        if (y == null || x == null) {
            log.error("{} invalidArgument reason=nullSeries", LOG_TAG);
            throw new NullPointerException("series must not be null");
        }
        if (y.size() != x.size()) {
            log.error("{} invalidArgument reason=sizeMismatch ySize={} xSize={}", LOG_TAG, y.size(), x.size());
            throw new IllegalArgumentException("y and x must have the same size");
        }
        return estimator.fit(x, y);
    }

    private static EngleGrangerResult complete(SimpleLinearRegressionResult ols, AdfResult residualTest) {
        EngleGrangerResult result = new EngleGrangerResult(ols.beta0(), ols.beta1(), ols.sigma(), ols.residuals(), residualTest);
        log.info("{} testCompleted alpha={} beta={} tau={} pValue={} lags={}", LOG_TAG,
                result.alpha(), result.beta(), residualTest.tau(), residualTest.pValue(), residualTest.lags());
        return result;
    }
}
