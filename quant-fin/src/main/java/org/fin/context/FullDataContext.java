package org.fin.context;

import org.fin.calendar.AlignerService;
import org.fin.loading.DataContainerFactory;
import org.fin.loading.DataLoader;

import lombok.Getter;
import org.math.common.MathUtil;
import org.fin.loading.LoadingException;
import org.fin.loading.DataContainer;
import org.fin.candles.CandleTimeSerie;
import org.fin.instruments.Instrument;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.imputation.ImputationStrategy;
import org.series.timegrid.TimeFrameAligner;
import org.series.timegrid.TimeGrid;
import org.series.timegrid.TimeGridFactory;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

public class FullDataContext implements DataContext {

    private static final Logger logger = LoggerFactory.getLogger(FullDataContext.class);

    private final Map<Instrument, DataContainer> data = new HashMap<>();
    /** Taille des séries par unité de temps, calculée une fois après chargement. */
    private final Map<TimeFrame, Integer> sizes = new HashMap<>();

    @Getter
    private final long end;
    @Getter
    private final long start;
    private final int initialSizeInstruments;
    @Getter
    private final TimeFrame[] timeFrames;

    /**
     * Charge les instruments sur chaque unité de temps ; un instrument en échec de chargement est ignoré.
     *
     * @throws IllegalStateException si les séries chargées n'ont pas la même taille sur une unité de temps
     */
    public FullDataContext(long start, long end, ImputationStrategy imputationStrategy,  List<DataLoader> dataLoaders, List<Instrument> instruments, List<TimeFrame> timeFrames) {

        logger.info("[CONTEXT] Full Context loading between {} and {} for {} instruments ({}), with: {}",
                TimeTools.fromLongToZonedDateTime(start, ZoneIdEnum.EUROPE_PARIS.getZoneId()),
                TimeTools.fromLongToZonedDateTime(end, ZoneIdEnum.EUROPE_PARIS.getZoneId()),
                instruments.size(),
                timeFrames.stream().map(TimeFrame::getLabel).collect(Collectors.joining(", ")),
                dataLoaders.stream().map(DataLoader::getLabel).collect(Collectors.joining(", "))
        );

        this.end = end;
        this.start = start;
        DataContainerFactory dataContainerFactory = new DataContainerFactory(imputationStrategy, dataLoaders.toArray(DataLoader[]::new));
        this.timeFrames =timeFrames.toArray(TimeFrame[]::new);
        Map<TimeFrame, TimeGrid> timeFrameTimeGridMap = new HashMap<>();
        for (TimeFrame timeFrame : timeFrames){
            timeFrameTimeGridMap.put(timeFrame, from(timeFrame, instruments));
        }

        this.initialSizeInstruments = instruments.size();
        for (Instrument instrument : instruments) {
            DataContainer dataContainer;
            try {
                dataContainer = dataContainerFactory.create(instrument,  timeFrameTimeGridMap);
                data.put(instrument, dataContainer);
            } catch (LoadingException e) {
                logger.warn("[CONTEXT] Failed to load {}: {}", instrument.getLabel(), e.getMessage());
            }
        }
        for (TimeFrame timeFrame : this.timeFrames) {
            sizes.put(timeFrame, loadedSize(timeFrame));
        }
        logger.info("[CONTEXT] End of the loading context - {}", getDescription());
    }

    /**
     * Taille commune des séries chargées sur {@code timeFrame}, 0 sans instrument chargé.
     *
     * @throws IllegalStateException si les tailles diffèrent : le contrat d'alignement est violé
     */
    private int loadedSize(TimeFrame timeFrame) {
        Set<Integer> loaded = data.values().stream()
                .map(container -> container.getCandleTimeSerie(timeFrame))
                .filter(Objects::nonNull)
                .map(CandleTimeSerie::size)
                .collect(Collectors.toSet());
        if (loaded.size() > 1) {
            logger.error("[CONTEXT] unalignedSeries timeFrame={} sizes={}", timeFrame, loaded);
            throw new IllegalStateException("series not aligned on " + timeFrame + ": sizes " + loaded);
        }
        return loaded.stream().findAny().orElse(0);
    }

    @Override
    public int getSize(TimeFrame timeFrame) {
        Integer size = sizes.get(timeFrame);
        if (size == null) {
            logger.error("[CONTEXT] invalidArgument reason=timeFrameNotLoaded timeFrame={}", timeFrame);
            throw new IllegalArgumentException("time frame not loaded: " + timeFrame);
        }
        return size;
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

    private TimeGrid from(TimeFrame timeFrame, Collection<Instrument> instruments){
        List<TimeGrid> timeGrids = new ArrayList<>();
        for (Instrument instrument : instruments){

            ZoneId zoneId = instrument.getZoneIdEnum().getZoneId();
            TimeFrameAligner aligner = AlignerService.get();
            long roundStart = TimeTools.fromZonedDateTimeToLong(aligner.alignCeil(TimeTools.fromLongToZonedDateTime(start, zoneId), timeFrame));
            long roundEnd = TimeTools.fromZonedDateTimeToLong(aligner.alignFloor(TimeTools.fromLongToZonedDateTime(end, zoneId), timeFrame));
            timeGrids.add(TimeGridFactory.create(roundStart, roundEnd, AlignerService.getValidDatePredicateBasedOnAligner(instrument, timeFrame), timeFrame, zoneId));
        }
        return TimeGridFactory.intersection(timeGrids);
    }

}