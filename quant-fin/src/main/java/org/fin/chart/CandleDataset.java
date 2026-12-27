package org.fin.chart;

import org.fin.candles.CandleTimeSerie;
import org.jfree.data.xy.AbstractXYDataset;
import org.jfree.data.xy.OHLCDataset;

/**
 * Vue JFreeChart d'une série de bougies, sans copie. L'abscisse est le rang de la bougie sur l'axe du graphique et non
 * sa date : les nuits, week-ends et jours fériés ne laissent ainsi aucun trou.
 */
final class CandleDataset extends AbstractXYDataset implements OHLCDataset {

    private final String name;
    private final CandleTimeSerie serie;
    private final int[] ranks;

    CandleDataset(String name, CandleTimeSerie serie, int[] ranks) {
        this.name = name;
        this.serie = serie;
        this.ranks = ranks;
    }

    @Override
    public int getSeriesCount() {
        return 1;
    }

    @Override
    public Comparable<?> getSeriesKey(int series) {
        return name;
    }

    @Override
    public int getItemCount(int series) {
        return ranks.length;
    }

    @Override
    public Number getX(int series, int item) {
        return ranks[item];
    }

    @Override
    public Number getY(int series, int item) {
        return getClose(series, item);
    }

    @Override
    public Number getOpen(int series, int item) {
        return getOpenValue(series, item);
    }

    @Override
    public double getOpenValue(int series, int item) {
        return serie.getOpenTimeSerie().getValue(item);
    }

    @Override
    public Number getHigh(int series, int item) {
        return getHighValue(series, item);
    }

    @Override
    public double getHighValue(int series, int item) {
        return serie.getHighTimeSerie().getValue(item);
    }

    @Override
    public Number getLow(int series, int item) {
        return getLowValue(series, item);
    }

    @Override
    public double getLowValue(int series, int item) {
        return serie.getLowTimeSerie().getValue(item);
    }

    @Override
    public Number getClose(int series, int item) {
        return getCloseValue(series, item);
    }

    @Override
    public double getCloseValue(int series, int item) {
        return serie.getCloseTimeSerie().getValue(item);
    }

    @Override
    public Number getVolume(int series, int item) {
        return getVolumeValue(series, item);
    }

    @Override
    public double getVolumeValue(int series, int item) {
        return serie.getVolumeTimeSerie().getValue(item);
    }
}
