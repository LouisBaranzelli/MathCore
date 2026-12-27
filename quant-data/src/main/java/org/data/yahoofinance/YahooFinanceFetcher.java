package org.data.yahoofinance;

import org.json.JSONObject;

import java.io.IOException;

/** Réponse JSON de Yahoo Finance pour une URL de l'API « chart ». */
@FunctionalInterface
interface YahooFinanceFetcher {

    JSONObject fetch(String url) throws IOException, InterruptedException;
}
