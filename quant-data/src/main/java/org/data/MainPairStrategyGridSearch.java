package org.data;

import org.data.csv.CsvInstrumentDataBase;
import org.data.yahoofinance.YahooFinanceLoader;
import org.fin.backtest.Backtest;
import org.fin.backtest.PairStrategyGridSearch;
import org.fin.context.DataContextException;
import org.fin.instruments.Field;
import org.fin.instruments.Instrument;
import org.fin.instruments.InstrumentService;
import org.fin.instruments.Zone;
import org.fin.portfolio.OneDealPerCompany;
import org.fin.strategies.pairs.PairTradingCalibration;
import org.math.optimizer.GridSearchOptimizer;
import org.math.vector.ArrayVector;
import org.math.vector.Vector;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.imputation.LastObservationCarriedForwardStrategy;
import org.series.timeserie.TimeFrame;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

public class MainPairStrategyGridSearch {
    private static final Zone ZONE = Zone.EUROPE;
    private static final Field FIELD = Field.BANKS;
    private static final Path CSV_DIRECTORY = Path.of("C:\\Users\\baran\\Documents\\csv_files");


    // --- Paramètres du backtest ---
    private static final String START_DATE = "2022-01-02";
    /** Dernier jour du backtest, inclus. */
    private static final String END_DATE = "2024-01-02";
    private static final TimeFrame TIME_FRAME = TimeFrame.D;


    public static void main(String[] args) throws DataContextException {

        List<Instrument> instruments = InstrumentService.findByFieldAndZone(FIELD, ZONE);
        long start = TimeTools.fromDayStringToLong(START_DATE, ZoneIdEnum.UTC);
        // Minuit UTC du lendemain : la bougie D du dernier jour est alors clôturée.
        long end = TimeTools.fromDayStringToLong(END_DATE, ZoneIdEnum.UTC) + Duration.ofDays(1).toSeconds();
        ImputationStrategy imputation = new LastObservationCarriedForwardStrategy(Duration.ofDays(5).toSeconds(), 0.0);

        CsvInstrumentDataBase csv = new CsvInstrumentDataBase(CSV_DIRECTORY);
        YahooFinanceLoader yahoo = new YahooFinanceLoader(csv, csv);
        // Logs du backtest coupés : il tourne une fois par réglage. Ceux du grid search restent affichés.
        Backtest<PairTradingCalibration> backtest = new Backtest<>(start, end, imputation, List.of(csv, yahoo),
                instruments, TIME_FRAME, null, true, OneDealPerCompany::new);

        PairStrategyGridSearch pairStrategyGridSearch = new PairStrategyGridSearch(instruments, backtest, 0.05, 1000, 0.001);

        List<Vector> gridArguments = List.of(ArrayVector.of(3.5, 4, 4.5, 5, 5.5, 6), ArrayVector.of(2, 2.5, 3, 3.5, 4, 4.5, 5, 5.5, 6));
        GridSearchOptimizer gridSearchOptimizer = new GridSearchOptimizer(gridArguments,0.3);
        gridSearchOptimizer.optimize(pairStrategyGridSearch);
    }

}
