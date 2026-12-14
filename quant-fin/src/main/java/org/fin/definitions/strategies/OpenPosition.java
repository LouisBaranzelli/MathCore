package org.fin.definitions.strategies;

import org.fin.definitions.candles.Candle;

/**
 * Position ouverte, avec la calibration figée à l'entrée.
 *
 * @param id         identifiant unique de la position
 * @param strategyId identifiant de la stratégie qui l'a ouverte
 * @param side       sens de la position
 * @param purchase   bougie d'achat
 * @param entryTime  instant d'entrée, en millisecondes epoch
 * @param calibration calibration au moment de l'entrée
 */
public record OpenPosition<C extends Calibration>(String id,
                                                  String strategyId,
                                                  Side side,
                                                  Candle purchase,
                                                  long entryTime,
                                                  C calibration) {
}
