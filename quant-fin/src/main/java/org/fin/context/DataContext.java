package org.fin.context;

import org.fin.candles.CandleTimeSerie;
import org.fin.instruments.Instrument;
import org.series.TimeTools;
import org.series.ZoneIdEnum;
import org.series.timeserie.TimeFrame;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public interface DataContext {

    CandleTimeSerie getCandleTimeSerie(Instrument instrument, TimeFrame timeFrame);

    public long getCurrentTimestamp();

    public Set<Instrument> getInstruments();

    /**
     * Dates des bougies sur {@code timeFrame}, les mêmes pour tous les instruments du contexte.
     *
     * @throws IllegalArgumentException si {@code timeFrame} n'est pas chargé dans le contexte
     */
    CandleTimeGrid getTimeGrid(TimeFrame timeFrame);

    /**
     * Nombre de bougies par série sur {@code timeFrame}. Les séries d'un contexte sont alignées : la taille est la
     * même pour tous ses instruments.
     *
     * @throws IllegalArgumentException si {@code timeFrame} n'est pas chargé dans le contexte
     */
    default int getSize(TimeFrame timeFrame) {
        return getTimeGrid(timeFrame).grid().size();
    }

    default public String getDescription(){

            String timeframesString = Arrays.stream(getTimeFrames())
                    .map(TimeFrame::getLabel)
                    .collect(Collectors.joining(", "));

            return String.format(Locale.ROOT, "Data context: %d companies loaded (%.1f %%), timeframes: %s, start date: %s, end date: %s",
                    getInstruments().size(),
                    getPercentLoaded(),
                    timeframesString,
                    TimeTools.fromLongToZonedDateTime(getStart(), ZoneIdEnum.EUROPE_PARIS.getZoneId()),
                    TimeTools.fromLongToZonedDateTime(getEnd(), ZoneIdEnum.EUROPE_PARIS.getZoneId())
            );
    }

    double getPercentLoaded();

    TimeFrame[] getTimeFrames();

    public long getStart();
    public long getEnd();
}
