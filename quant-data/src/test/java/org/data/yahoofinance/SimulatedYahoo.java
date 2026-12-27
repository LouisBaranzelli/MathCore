package org.data.yahoofinance;

import org.fin.instruments.Country;
import org.fin.instruments.GeographicInstrument;
import org.json.JSONArray;
import org.json.JSONObject;
import org.series.timeserie.TimeFrame;

import java.io.IOException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Serveur Yahoo simulé : répond aux URL du vrai loader avec les séances réelles de 2026 de Paris, Londres et New York.
 * Les horaires et fermetures sont écrits en dur, sans passer par le calendrier de la bibliothèque, qui est testé.
 * <p>
 * Dates des bougies, comme le fait Yahoo : ouverture de la séance en D, lundi minuit en WK, ouverture de la bougie en
 * intraday (à New York, les bougies d'une heure commencent donc à 9 h 30, 10 h 30...). {@link YahooLiveTest} compare ces
 * hypothèses au vrai Yahoo.
 * <p>
 * <b>Le prix dit l'heure.</b> Il monte sans cesse avec le temps ({@link #priceAt}) : la clôture d'une bougie désigne
 * l'instant où elle a été connue. Une bougie mal datée, mal complétée ou venue du futur se voit donc à son prix, et les
 * unités de temps sont cohérentes entre elles (la clôture WK est celle du dernier jour).
 */
final class SimulatedYahoo implements YahooFinanceFetcher {

    private static final Map<Country, LocalTime[]> HOURS = Map.of(
            Country.FR, new LocalTime[]{LocalTime.of(9, 0), LocalTime.of(17, 30)},
            Country.GB, new LocalTime[]{LocalTime.of(8, 0), LocalTime.of(16, 30)},
            Country.US, new LocalTime[]{LocalTime.of(9, 30), LocalTime.of(16, 0)});

    private static final Map<Country, Set<LocalDate>> CLOSED = Map.of(
            Country.FR, days("2026-01-01", "2026-04-03", "2026-04-06", "2026-05-01", "2026-12-25"),
            Country.GB, days("2026-01-01", "2026-04-03", "2026-04-06", "2026-05-04", "2026-05-25", "2026-08-31", "2026-12-25", "2026-12-28"),
            Country.US, days("2026-01-01", "2026-01-19", "2026-02-16", "2026-04-03", "2026-05-25", "2026-06-19", "2026-07-03",
                    "2026-09-07", "2026-11-26", "2026-12-25"));

    /** Clôtures avancées, en heure locale. */
    private static final Map<Country, Map<LocalDate, LocalTime>> EARLY_CLOSES = Map.of(
            Country.FR, Map.of(LocalDate.parse("2026-12-24"), LocalTime.of(14, 5), LocalDate.parse("2026-12-31"), LocalTime.of(14, 5)),
            Country.GB, Map.of(LocalDate.parse("2026-12-24"), LocalTime.of(12, 30), LocalDate.parse("2026-12-31"), LocalTime.of(12, 30)),
            Country.US, Map.of(LocalDate.parse("2026-11-27"), LocalTime.of(13, 0), LocalDate.parse("2026-12-24"), LocalTime.of(13, 0)));

    private static final Instant ORIGIN = Instant.parse("2025-01-01T00:00:00Z");

    private final Map<String, GeographicInstrument> listed;
    private final Set<String> nullCandles = new HashSet<>();
    private final Set<String> absentCandles = new HashSet<>();
    private final List<String> requests = new ArrayList<>();
    /** Par défaut, après toutes les séances simulées : aucune bougie n'est provisoire. */
    private Instant now = Instant.parse("2027-01-15T00:00:00Z");

    /** Bougie : sa date selon Yahoo, son premier et son dernier instant de cotation. */
    private record Period(ZonedDateTime label, ZonedDateTime open, ZonedDateTime close) {
    }

    SimulatedYahoo(GeographicInstrument... listed) {
        this.listed = Arrays.stream(listed).collect(Collectors.toMap(GeographicInstrument::getTicker, instrument -> instrument));
    }

    /** Yahoo renvoie la date, avec des prix à null. */
    SimulatedYahoo withNullCandle(GeographicInstrument instrument, TimeFrame timeFrame, String... localDateTimes) {
        Arrays.stream(localDateTimes).forEach(date -> nullCandles.add(key(instrument, timeFrame, LocalDateTime.parse(date))));
        return this;
    }

    /** Yahoo ne renvoie pas la date du tout. */
    SimulatedYahoo withoutCandle(GeographicInstrument instrument, TimeFrame timeFrame, String... localDateTimes) {
        Arrays.stream(localDateTimes).forEach(date -> absentCandles.add(key(instrument, timeFrame, LocalDateTime.parse(date))));
        return this;
    }

    /** Heure du serveur : rien n'existe après, et le prix d'une bougie en cours est celui de cet instant. */
    SimulatedYahoo at(String instant) {
        now = Instant.parse(instant);
        return this;
    }

    Clock clock() {
        return Clock.fixed(now, ZoneOffset.UTC);
    }

    /** URL reçues depuis la création. */
    List<String> requests() {
        return List.copyOf(requests);
    }

    /** Prix à un instant : une unité par heure écoulée. */
    static double priceAt(Instant instant) {
        return 100 + Duration.between(ORIGIN, instant).toSeconds() / 3600.0;
    }

    /** Clôture d'une séance, dont on déduit le prix de clôture attendu en D. */
    static Instant sessionClose(GeographicInstrument instrument, LocalDate day) {
        LocalTime close = EARLY_CLOSES.get(instrument.getCountry()).getOrDefault(day, HOURS.get(instrument.getCountry())[1]);
        return day.atTime(close).atZone(zone(instrument)).toInstant();
    }

    static Instant sessionOpen(GeographicInstrument instrument, LocalDate day) {
        return day.atTime(HOURS.get(instrument.getCountry())[0]).atZone(zone(instrument)).toInstant();
    }

    static boolean isOpen(GeographicInstrument instrument, LocalDate day) {
        return day.getDayOfWeek().compareTo(DayOfWeek.SATURDAY) < 0 && !CLOSED.get(instrument.getCountry()).contains(day);
    }

    @Override
    public JSONObject fetch(String url) throws IOException {
        requests.add(url);
        String ticker = url.substring(url.lastIndexOf('/') + 1, url.indexOf('?'));
        Map<String, String> query = Arrays.stream(url.substring(url.indexOf('?') + 1).split("&"))
                .map(parameter -> parameter.split("="))
                .collect(Collectors.toMap(pair -> pair[0], pair -> pair[1]));
        GeographicInstrument instrument = listed.get(ticker);
        if (instrument == null) {
            throw new IOException("HTTP 404 : Not Found");
        }
        TimeFrame timeFrame = Arrays.stream(TimeFrame.values())
                .filter(candidate -> YahooFinanceIntervalService.getInterval(candidate).equals(query.get("interval")))
                .findFirst().orElseThrow();
        Instant from = Instant.ofEpochSecond(Long.parseLong(query.get("period1")));
        Instant to = Instant.ofEpochSecond(Long.parseLong(query.get("period2")));
        return response(instrument, timeFrame, periods(instrument, timeFrame, from, to).stream()
                .filter(period -> period.open().toInstant().isBefore(now))
                .map(period -> new Period(period.label(), period.open(), min(period.close(), now.atZone(zone(instrument)))))
                .toList());
    }

    private JSONObject response(GeographicInstrument instrument, TimeFrame timeFrame, List<Period> periods) {
        JSONArray timestamps = new JSONArray();
        Map<String, JSONArray> quote = new HashMap<>();
        Stream.of("open", "high", "low", "close", "volume").forEach(field -> quote.put(field, new JSONArray()));
        for (Period period : periods) {
            String key = key(instrument, timeFrame, period.label().toLocalDateTime());
            if (absentCandles.contains(key)) {
                continue;
            }
            boolean isNull = nullCandles.contains(key);
            double open = priceAt(period.open().toInstant());
            double close = priceAt(period.close().toInstant());
            timestamps.put(period.label().toEpochSecond());
            quote.get("open").put(isNull ? JSONObject.NULL : (Object) open);
            quote.get("low").put(isNull ? JSONObject.NULL : (Object) (open - 1));
            quote.get("high").put(isNull ? JSONObject.NULL : (Object) (close + 1));
            quote.get("close").put(isNull ? JSONObject.NULL : (Object) close);
            quote.get("volume").put(isNull ? JSONObject.NULL : (Object) (close * 10));
        }
        JSONObject result = new JSONObject()
                .put("indicators", new JSONObject().put("quote", new JSONArray().put(new JSONObject(quote))));
        if (!timestamps.isEmpty()) {
            result.put("timestamp", timestamps); // sans donnée, Yahoo omet ce champ
        }
        return new JSONObject().put("chart", new JSONObject().put("result", new JSONArray().put(result)));
    }

    private static List<Period> periods(GeographicInstrument instrument, TimeFrame timeFrame, Instant from, Instant to) {
        ZoneId zone = zone(instrument);
        // Une semaine de marge de chaque côté : le filtre final décide.
        List<LocalDate> sessions = from.atZone(zone).toLocalDate().minusDays(7)
                .datesUntil(to.atZone(zone).toLocalDate().plusDays(8))
                .filter(day -> isOpen(instrument, day))
                .toList();
        Stream<Period> periods = switch (timeFrame) {
            case D -> sessions.stream().map(day -> {
                ZonedDateTime open = sessionOpen(instrument, day).atZone(zone);
                return new Period(open, open, sessionClose(instrument, day).atZone(zone));
            });
            case WK -> sessions.stream()
                    .collect(Collectors.groupingBy(day -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))))
                    .entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .map(week -> new Period(week.getKey().atStartOfDay(zone),
                            sessionOpen(instrument, week.getValue().getFirst()).atZone(zone),
                            sessionClose(instrument, week.getValue().getLast()).atZone(zone)));
            case MI, MI5, MI15, MI30, HR -> sessions.stream().flatMap(day -> {
                ZonedDateTime close = sessionClose(instrument, day).atZone(zone);
                return Stream.iterate(sessionOpen(instrument, day).atZone(zone), open -> open.isBefore(close), open -> open.plus(timeFrame.getDuration()))
                        .map(open -> new Period(open, open, min(open.plus(timeFrame.getDuration()), close)));
            });
        };
        return periods.filter(period -> !period.label().toInstant().isBefore(from) && period.label().toInstant().isBefore(to)).toList();
    }

    private static ZonedDateTime min(ZonedDateTime a, ZonedDateTime b) {
        return a.isBefore(b) ? a : b;
    }

    /** En D et WK, seul le jour identifie la bougie. */
    private static String key(GeographicInstrument instrument, TimeFrame timeFrame, LocalDateTime label) {
        boolean daily = timeFrame == TimeFrame.D || timeFrame == TimeFrame.WK;
        return instrument.getTicker() + " " + timeFrame + " " + (daily ? label.toLocalDate() : label);
    }

    private static ZoneId zone(GeographicInstrument instrument) {
        return instrument.getZoneIdEnum().getZoneId();
    }

    private static Set<LocalDate> days(String... days) {
        return Arrays.stream(days).map(LocalDate::parse).collect(Collectors.toUnmodifiableSet());
    }
}
