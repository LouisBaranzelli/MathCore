package org.data.yahoofinance;

import org.common.FetcherUrl;
import org.fin.instruments.Instrument;
import org.json.JSONArray;
import org.json.JSONObject;
import org.series.timeserie.TimeFrame;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

/**
 * « Bonne valeur » des tests : les clôtures lues directement dans la réponse de Yahoo, sans passer par le loader, le CSV, le
 * calendrier, les grilles ni l'imputation, qui sont testés.
 * <p>
 * En WK, la référence est la dernière clôture journalière de la semaine, et non la bougie hebdomadaire de Yahoo : deux
 * sources différentes doivent donner le même prix.
 */
final class YahooReference {

    private static final Map<String, NavigableMap<Instant, Double>> CACHE = new ConcurrentHashMap<>();

    private YahooReference() {
    }

    /**
     * Clôtures par date de bougie : le jour à minuit UTC en D, le vendredi à minuit UTC en WK, l'ouverture en intraday. Les
     * bougies sans prix sont absentes.
     */
    static NavigableMap<Instant, Double> closes(Instrument instrument, TimeFrame timeFrame, Instant start, Instant end) {
        return CACHE.computeIfAbsent(instrument.getTicker() + timeFrame + start + end, key -> read(instrument, timeFrame, start, end));
    }

    /** Clôture connue à une date de la grille : celle de cette date, sinon la précédente. C'est ce que doit donner la complétion. */
    static double closeAt(Instrument instrument, TimeFrame timeFrame, Instant start, Instant end, Instant date) {
        return closes(instrument, timeFrame, start, end).floorEntry(date).getValue();
    }

    private static NavigableMap<Instant, Double> read(Instrument instrument, TimeFrame timeFrame, Instant start, Instant end) {
        TimeFrame source = timeFrame == TimeFrame.WK ? TimeFrame.D : timeFrame;
        String url = "https://query1.finance.yahoo.com/v8/finance/chart/%s?interval=%s&period1=%d&period2=%d".formatted(
                instrument.getTicker(), YahooFinanceIntervalService.getInterval(source), start.getEpochSecond(), end.getEpochSecond());
        JSONObject result;
        try {
            result = new FetcherUrl(url).fetch().getJSONObject("chart").getJSONArray("result").getJSONObject(0);
        } catch (IOException e) {
            throw new IllegalStateException("Yahoo does not answer: " + url, e);
        }
        JSONArray timestamps = result.getJSONArray("timestamp");
        JSONArray closes = result.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).getJSONArray("close");
        ZoneId zone = instrument.getZoneIdEnum().getZoneId();
        NavigableMap<Instant, Double> reference = new TreeMap<>();
        // Dates croissantes : en WK, le dernier jour de la semaine remplace les précédents.
        IntStream.range(0, timestamps.length())
                .filter(i -> !closes.isNull(i))
                .forEach(i -> reference.put(label(Instant.ofEpochSecond(timestamps.getLong(i)), timeFrame, zone), closes.getDouble(i)));
        return reference;
    }

    private static Instant label(Instant open, TimeFrame timeFrame, ZoneId zone) {
        LocalDate day = open.atZone(zone).toLocalDate();
        return switch (timeFrame) {
            case D -> day.atStartOfDay(ZoneOffset.UTC).toInstant();
            case WK -> day.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)).atStartOfDay(ZoneOffset.UTC).toInstant();
            case MI, MI5, MI15, MI30, HR -> open;
        };
    }
}
