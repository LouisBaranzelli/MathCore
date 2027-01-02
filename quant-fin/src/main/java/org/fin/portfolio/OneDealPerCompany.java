package org.fin.portfolio;

import org.fin.instruments.Instrument;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.ExitReason;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.series.timeserie.TimeFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * Au plus une position ouverte par entreprise, quel que soit le sens de la jambe : la première arrivée l'occupe jusqu'à
 * sa clôture. Après une sortie en {@link ExitReason#BREAKDOWN} ou {@link ExitReason#DRIFT}, ses entreprises sont en pause
 * pendant {@value #TIME_DELAY_MIN_BETWEEN_FAIL} unités de temps de la calibration.
 * Une entreprise est un {@link Instrument} : deux classes d'actions (GOOG, GOOGL) comptent pour deux.
 * Non thread-safe.
 */
public final class OneDealPerCompany implements WalletManager {

    private static final Logger log = LoggerFactory.getLogger(OneDealPerCompany.class);
    private static final String LOG_TAG = "[ONE DEAL PER COMPANY]";
    private static final int TIME_DELAY_MIN_BETWEEN_FAIL = 30;
    private final Map<Instrument, Long> failedPositionMemory = new HashMap<>();

    private final Set<Instrument> busy = new HashSet<>();

    @Override
    public double allocate(OpenPosition<?> position) {
        List<Instrument> companies = companies(position);
        List<String> taken = companies.stream().filter(busy::contains).map(Instrument::getTicker).toList();

        companies.forEach(c -> {
            if (failedPositionMemory.containsKey(c)) {
                long lastFailed = failedPositionMemory.get(c);
                if (validTimeSiceLastFail(lastFailed, position.entryTime(), position.calibration().timeFrame())){
                    failedPositionMemory.remove(c);
                }
            }
        });
        List<String> paused = companies.stream().filter(failedPositionMemory::containsKey).map(Instrument::getTicker).toList();
        if (!paused.isEmpty()) {
            log.debug("{} positionRefused reason=companyPaused key={} paused={}", LOG_TAG, position.calibration().key(), paused);
            return 0;
        }

        if (!taken.isEmpty()) {
            log.debug("{} positionRefused reason=companyBusy key={} busy={}", LOG_TAG, position.calibration().key(), taken);
            return 0;
        }

        busy.addAll(companies);
        return 1;
    }

    private boolean validTimeSiceLastFail(long lastFailed, long todayAttempt, TimeFrame timeFrame) {
        return (todayAttempt - lastFailed) / timeFrame.getDuration().getSeconds() > TIME_DELAY_MIN_BETWEEN_FAIL;
    }

    @Override
    public void onClose(ClosePosition<?> closed) {
        if (closed.reason() == ExitReason.BREAKDOWN || closed.reason() == ExitReason.DRIFT) {
            closed.position().legs().forEach(l -> {
                failedPositionMemory.put(l.instrument(), closed.exitTime());
            });

        }
        companies(closed.position()).forEach(busy::remove);
    }

    private static List<Instrument> companies(OpenPosition<?> position) {
        return position.legs().stream().map(FilledLeg::instrument).toList();
    }
}
