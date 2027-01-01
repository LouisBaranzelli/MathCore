package org.fin.portfolio;

import org.fin.instruments.Instrument;
import org.fin.strategies.ClosePosition;
import org.fin.strategies.FilledLeg;
import org.fin.strategies.OpenPosition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Au plus une position ouverte par entreprise, quel que soit le sens de la jambe : la première arrivée l'occupe jusqu'à
 * sa clôture. Une entreprise est un {@link Instrument} : deux classes d'actions (GOOG, GOOGL) comptent pour deux.
 * Non thread-safe.
 */
public final class OneDealPerCompany implements WalletManager {

    private static final Logger log = LoggerFactory.getLogger(OneDealPerCompany.class);
    private static final String LOG_TAG = "[ONE DEAL PER COMPANY]";

    private final Set<Instrument> busy = new HashSet<>();

    @Override
    public double allocate(OpenPosition<?> position) {
        List<Instrument> companies = companies(position);
        List<String> taken = companies.stream().filter(busy::contains).map(Instrument::getTicker).toList();
        if (!taken.isEmpty()) {
            log.debug("{} positionRefused reason=companyBusy key={} busy={}", LOG_TAG, position.calibration().key(), taken);
            return 0;
        }
        busy.addAll(companies);
        return 1;
    }

    @Override
    public void onClose(ClosePosition<?> closed) {
        companies(closed.position()).forEach(busy::remove);
    }

    private static List<Instrument> companies(OpenPosition<?> position) {
        return position.legs().stream().map(FilledLeg::instrument).toList();
    }
}
