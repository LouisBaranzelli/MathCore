package org.statistics.frequentist.estimator.parametric.mle;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.statistics.data.Sample;
import org.statistics.frequentist.estimator.nonparametric.bootstrap.VectorPointEstimate;
import org.statistics.frequentist.estimator.parametric.model.ParametricModel;
import org.math.function.FiniteDifferenceHessianCalculator;
import org.math.function.MultivariateFunction;
import org.math.matrix.Matrix;
import org.math.matrix.SymmetricMatrix;
import org.math.optimizer.ConvergenceException;
import org.math.optimizer.MultivariateOptimizer;
import org.math.optimizer.NelderMeadOptimizer;
import org.math.optimizer.OptimizationResult;
import org.math.vector.Vector;
import org.math.common.PerformanceMonitor;


public class MaximumLikelihoodEstimator {

    private static final Logger log = LoggerFactory.getLogger(MaximumLikelihoodEstimator.class);
    private static final String LOG_TAG = "[MAXIMUM LIKELIHOOD ESTIMATOR]";

    private final MultivariateOptimizer optimizer;

    public MaximumLikelihoodEstimator() {
        this(new NelderMeadOptimizer(1e-2, 200));
    }

    public MaximumLikelihoodEstimator(MultivariateOptimizer optimizer) {
        this.optimizer = optimizer;
    }

    public MleResult estimate(ParametricModel<?> parametricModel, Sample datas, Vector initialGuess) throws ConvergenceException {

        if (!parametricModel.isValidParameterSet(initialGuess)){
            log.error("{} invalidArgument reason=invalidInitialGuess initialGuess={}", LOG_TAG, initialGuess);
            throw new ConvergenceException("Wrong dimension initial guess: " + initialGuess.toString());
        }

        log.trace("{} estimateStart model={} size={} optimizer={}", LOG_TAG, parametricModel.getClass().getSimpleName(), datas.size(),
                optimizer.getClass().getSimpleName());

        return PerformanceMonitor.measure(log, LOG_TAG, "estimate", () -> {
            MultivariateFunction nllFunction = new NegativeLogLikelihoodFunction(datas, parametricModel);
            OptimizationResult result = optimizer.optimize(nllFunction, initialGuess);

            if (!result.converged()){
                log.error("{} estimateFailed reason=notConverged terminationReason={}", LOG_TAG, result.terminationReason());
                throw new ConvergenceException("Fail to converge: " + result.terminationReason());
            }

            log.debug("{} optimizationConverged negativeLogLikelihood={}", LOG_TAG, result.minCost());

            Vector thetaHat = result.point();
            int sampleSize = datas.size();

            // Variance estimation via the inverse of the Hessian (Fisher Information)
            FiniteDifferenceHessianCalculator finiteDifferenceHessianCalculator = new FiniteDifferenceHessianCalculator();

            SymmetricMatrix hessian = finiteDifferenceHessianCalculator.computeHessian(nllFunction, thetaHat);
            Matrix covarianceMatrix = hessian.invert();

            log.info("{} estimateCompleted model={} thetaHat={}", LOG_TAG, parametricModel.getClass().getSimpleName(), thetaHat);

            VectorPointEstimate vectorPointEstimate = new VectorPointEstimate(thetaHat, covarianceMatrix, sampleSize);
            return new MleResult(vectorPointEstimate, -result.minCost());
        });
    }
}