package org.fin.context;

import org.fin.calendar.AlignerService;
import org.fin.loading.DataContainerFactory;
import org.fin.loading.DataLoader;
import org.fin.loading.IncompleteDataException;

import lombok.Getter;
import org.math.common.MathUtil;
import org.fin.loading.LoadingException;
import org.fin.loading.DataContainer;
import org.fin.candles.CandleTimeSerie;
import org.fin.instruments.Instrument;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeGrid;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Contexte chargé depuis des {@link DataLoader}, tel qu'on le connaît à {@code end} : comme dans {@link SliceDataContext},
 * seules les bougies clôturées à {@code end} sont visibles. Pour avoir la bougie {@code D} de mardi, {@code end} doit être
 * au plus tôt mercredi 00:00 UTC ; pour la bougie {@code WK}, lundi 00:00 UTC suivant.
 */
public class FullDataContext implements DataContext {

    private static final Logger logger = LoggerFactory.getLogger(FullDataContext.class);

    private final Map<Instrument, DataContainer> data = new HashMap<>();
    /** Grille commune à toutes les séries, par unité de temps. */
    private final Map<TimeFrame, TimeGrid> commonGrids = new EnumMap<>(TimeFrame.class);

    @Getter
    private final long end;
    @Getter
    private final long start;
    private final int initialSizeInstruments;
    @Getter
    private final TimeFrame[] timeFrames;

    /**
     * Contexte sur les seules dates communes à tous les instruments ({@link CommonGridMode#INTERSECTION}), avec le seuil
     * {@link DataContainerFactory#DEFAULT_MAX_COMPLETED_SHARE}.
     */
    public FullDataContext(long start, long end, ImputationStrategy imputationStrategy,  List<DataLoader> dataLoaders, List<Instrument> instruments, List<TimeFrame> timeFrames) throws DataContextException {
        this(start, end, imputationStrategy, dataLoaders, instruments, timeFrames, CommonGridMode.INTERSECTION, DataContainerFactory.DEFAULT_MAX_COMPLETED_SHARE);
    }

    /**
     * Charge les instruments sur une grille commune par unité de temps. Tous les instruments demandés doivent être
     * chargés : un instrument absent fausserait en silence les calculs qui suivent.
     *
     * @param gridMode dates retenues : celles de tous les instruments, ou celles d'au moins un
     * @param maxCompletedShare part maximale des dates de la grille à compléter, par instrument et par unité de temps, dans
     *                          [0, 1]. Toute date sans bougie compte, y compris hors des heures de l'instrument
     * @throws DataContextException si aucun loader ne fournit un des instruments (l'erreur nomme tous les absents), si
     *                              les instruments n'ont aucune date commune sur une unité de temps, si aucune bougie
     *                              n'y est clôturée à {@code end}, ou si les données d'un instrument sont trop
     *                              incomplètes
     */
    public FullDataContext(long start, long end, ImputationStrategy imputationStrategy,  List<DataLoader> dataLoaders, List<Instrument> instruments, List<TimeFrame> timeFrames, CommonGridMode gridMode, double maxCompletedShare) throws DataContextException {

        Objects.requireNonNull(gridMode, "gridMode must not be null");
        logger.info("[CONTEXT] Full Context loading between {} and {} for {} instruments ({}), with: {}",
                TimeTools.fromLongToZonedDateTime(start, ZoneIdEnum.EUROPE_PARIS.getZoneId()),
                TimeTools.fromLongToZonedDateTime(end, ZoneIdEnum.EUROPE_PARIS.getZoneId()),
                instruments.size(),
                timeFrames.stream().map(TimeFrame::getLabel).collect(Collectors.joining(", ")),
                dataLoaders.stream().map(DataLoader::getLabel).collect(Collectors.joining(", "))
        );

        this.end = end;
        this.start = start;
        DataContainerFactory dataContainerFactory = new DataContainerFactory(imputationStrategy, maxCompletedShare, dataLoaders.toArray(DataLoader[]::new));
        this.timeFrames =timeFrames.toArray(TimeFrame[]::new);
        for (TimeFrame timeFrame : timeFrames){
            commonGrids.put(timeFrame, commonGrid(timeFrame, instruments, gridMode));
        }

        this.initialSizeInstruments = instruments.size();
        Map<Instrument, LoadingException> failures = new LinkedHashMap<>();
        for (Instrument instrument : instruments) {
            DataContainer dataContainer;
            try {
                dataContainer = dataContainerFactory.create(start, end, instrument, commonGrids);
                data.put(instrument, dataContainer);
            } catch (IncompleteDataException e) {
                logger.error("[CONTEXT] incompleteData ticker={} reason={}", instrument.getTicker(), e.getMessage());
                failures.put(instrument, e);
//                throw new DataContextException("Incomplete data: " + e.getMessage(), e);
            } catch (LoadingException e) {
                logger.error("[CONTEXT] loadingFailed ticker={} reason={}", instrument.getTicker(), e.getMessage());
                failures.put(instrument, e);
            }
        }
        logger.info("[CONTEXT] End of the loading context - {}", getDescription());
        if (!failures.isEmpty()) {
            throw notLoaded(failures);
        }
    }

    @Override
    public CandleTimeGrid getTimeGrid(TimeFrame timeFrame) {
        TimeGrid grid = commonGrids.get(timeFrame);
        if (grid == null) {
            logger.error("[CONTEXT] invalidArgument reason=timeFrameNotLoaded timeFrame={}", timeFrame);
            throw new IllegalArgumentException("time frame not loaded: " + timeFrame);
        }
        return new CandleTimeGrid(grid, timeFrame);
    }

    @Override
    public CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame) {
        DataContainer container = data.get(instrument);
        if (container == null) {
            throw new IllegalArgumentException("No loaded data available for instrument: " + instrument.getLabel());
        }
        CandleTimeSerie candleTimeSerie = container.getCandleTimeSerie(timeFrame);
        if (candleTimeSerie == null) {
            throw new IllegalArgumentException(String.format("No loaded data available for time frame: %s for %s", instrument.getLabel(), instrument.getLabel()));
        }
        return  candleTimeSerie;
    }

    @Override
    public long getCurrentTimestamp() {
        return end;
    }

    @Override
    public Set<Instrument> getInstruments() {
        return Collections.unmodifiableSet(data.keySet());
    }

    @Override
    public double getPercentLoaded() {
        return  initialSizeInstruments > 0
                ? MathUtil.round((double) getInstruments().size() * 100 / initialSizeInstruments, 1)
                : 0.0;
    }

    /** Erreur qui nomme chaque instrument absent, avec la raison donnée par les loaders. */
    private static DataContextException notLoaded(Map<Instrument, LoadingException> failures) {
        String details = failures.entrySet().stream()
                .map(failure -> failure.getKey().getLabel() + " [" + failure.getValue().getMessage() + "]")
                .collect(Collectors.joining(", "));
        return new DataContextException("Instruments not loaded: " + details, failures.values().iterator().next());
    }

    /** Dates communes aux instruments, jusqu'à la dernière bougie clôturée à {@code end}. */
    private TimeGrid commonGrid(TimeFrame timeFrame, Collection<Instrument> instruments, CommonGridMode gridMode) throws DataContextException {
        CandleTimeGrid expected;
        try {
            expected = new CandleTimeGrid(gridMode.merge(instruments.stream()
                    .map(instrument -> AlignerService.getExpectedGrid(instrument, timeFrame, start, end))
                    .toList()), timeFrame);
        } catch (IllegalArgumentException e) {
            logger.error("[CONTEXT] noCommonGrid timeFrame={} reason={}", timeFrame, e.getMessage());
            throw new DataContextException("No common grid on " + timeFrame + ": " + e.getMessage(), e);
        }
        int last = expected.lastClosedIndex(end);
        if (last < 0) {
            logger.error("[CONTEXT] noClosedCandle timeFrame={} start={} end={}", timeFrame, start, end);
            throw new DataContextException("No closed " + timeFrame + " candle between start and end");
        }
        return expected.slice(0, last).grid();
    }

}
