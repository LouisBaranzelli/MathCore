package org.fin.portfolio;

import org.fin.strategies.ClosePosition;
import org.fin.strategies.OpenPosition;

/**
 * Décide combien miser sur une position que la stratégie veut ouvrir. Une instance suit les positions d'un seul
 * backtest : en créer une neuve pour chaque exécution.
 */
public interface WalletManager {

    /**
     * Appelé avant l'ouverture. Une réponse non nulle engage la mise, jusqu'à {@link #onClose}.
     *
     * @return part de la mise à engager, de 0 (position refusée) à 1 (mise complète)
     */
    double allocate(OpenPosition<?> position);

    /** Libère ce que la position occupait. */
    void onClose(ClosePosition<?> closed);

    /** Mise complète sur toutes les positions, sans limite. */
    static WalletManager unlimited() {
        return new WalletManager() {
            @Override
            public double allocate(OpenPosition<?> position) {
                return 1;
            }

            @Override
            public void onClose(ClosePosition<?> closed) {
            }
        };
    }
}
