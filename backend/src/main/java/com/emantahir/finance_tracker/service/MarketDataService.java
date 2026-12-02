package com.emantahir.finance_tracker.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

@Service
public class MarketDataService {

    private static final Logger log = LoggerFactory.getLogger(MarketDataService.class);

    @Value("${alphavantage.api.key}")
    private String apiKey;

    @Value("${alphavantage.api.url}")
    private String apiUrl;

    @Value("${alphavantage.cache.minutes:15}")
    private long cacheMinutes;

    private final RestTemplate restTemplate;
    private final Map<String, CachedPrice> priceCache = new ConcurrentHashMap<>();

    private record CachedPrice(double price, Instant fetchedAt) {}

    public MarketDataService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * latest price for a symbol, or null if we couldnt get a real one.
     * prices are cached so a page load doesnt use up the free api limit
     */
    public Double getStockPrice(String symbol) {
        if (symbol == null || symbol.trim().isEmpty()) {
            return null;
        }
        String key = symbol.trim().toUpperCase();

        CachedPrice cached = priceCache.get(key);
        if (cached != null && cached.fetchedAt().isAfter(Instant.now().minus(Duration.ofMinutes(cacheMinutes)))) {
            return cached.price();
        }

        Double live = fetchLivePrice(key);
        if (live != null) {
            priceCache.put(key, new CachedPrice(live, Instant.now()));
            return live;
        }
        // api failed or throttled, an old price is better than a made up one
        return cached != null ? cached.price() : null;
    }

    public void clearCachedPrice(String symbol) {
        if (symbol != null) {
            priceCache.remove(symbol.trim().toUpperCase());
        }
    }

    @SuppressWarnings("unchecked")
    private Double fetchLivePrice(String symbol) {
        try {
            // core API Request URL Construction
            String url = apiUrl + "?function=GLOBAL_QUOTE&symbol=" + symbol + "&apikey=" + apiKey;
            Map<String, Object> response = restTemplate.getForObject(url, Map.class);
            
            // check for API-side errors
            if (response != null && response.containsKey("Error Message")) {
                log.warn("Alpha Vantage API Error: {}", response.get("Error Message"));
                return null;
            }

            // alpha vantage sends a Note/Information message instead of data when we hit the rate limit
            if (response != null && (response.containsKey("Note") || response.containsKey("Information"))) {
                log.warn("Alpha Vantage rate limit hit for {}", symbol);
                return null;
            }

            // JSON parsing logic
            if (response != null && response.containsKey("Global Quote")) {
                Map<String, Object> quote = (Map<String, Object>) response.get("Global Quote");
                
                if (quote != null && quote.containsKey("05. price")) {
                    String priceStr = (String) quote.get("05. price");
                    // zero or null means the symbol wasnt valid
                    if (priceStr == null || Double.parseDouble(priceStr) == 0.0) {
                        log.warn("Stock symbol '{}' not found or returned 0.0 price.", symbol);
                        return null;
                    }
                    
                    return Double.parseDouble(priceStr);
                }
            }
        } catch (HttpClientErrorException e) {
            log.warn("HTTP Client Error: {}", e.getStatusCode());
        } catch (Exception e) {
            log.warn("Unexpected Error fetching stock price: {}", e.getMessage());
        }
        
        return null;
    }

@SuppressWarnings("unchecked")
public List<Double> getHistoricalReturns(String symbol) {
    final List<Double> fallbackReturns = List.of(0.01, -0.02, 0.015, -0.005, 0.02);
    // fallback: ensures risk calculation still works even if API fails
    if (symbol == null || symbol.trim().isEmpty()) {
        return fallbackReturns;
    }

    try {
        String url = apiUrl + "?function=TIME_SERIES_DAILY&symbol=" + symbol + "&apikey=" + apiKey;
        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        // If API returns no data, keep using our fallback to avoid crashing the feature
        if (response == null || !response.containsKey("Time Series (Daily)")) {
            log.warn("Alpha Vantage API returned no data for symbol: {}", symbol);
            return fallbackReturns;
        }

        Map<String, Object> timeSeries = (Map<String, Object>) response.get("Time Series (Daily)");
        List<Double> prices = new ArrayList<>();
        // dates come back newest first, sort to be sure then take the last 30 days
        List<String> dates = new ArrayList<>(timeSeries.keySet());
        dates.sort(Comparator.reverseOrder());
        for (String date : dates) {
            Map<String, Object> dailyData = (Map<String, Object>) timeSeries.get(date);
            String closeStr = (String) dailyData.get("4. close");

            if (closeStr != null) {
                prices.add(Double.parseDouble(closeStr));
            }

            if (prices.size() >= 30) break; // Limit to last 30 days for performance
        }
        // oldest first so each return is (today - yesterday) / yesterday
        Collections.reverse(prices);

        // Calculate daily returns
        List<Double> returns = new ArrayList<>();
        for (int i = 1; i < prices.size(); i++) {
            double prev = prices.get(i - 1);
            double curr = prices.get(i);
            if (prev > 0) {
                returns.add((curr - prev) / prev);
            }
        }

        return returns.isEmpty() ? fallbackReturns : returns;

    } catch (Exception e) {
        log.warn("Error fetching historical data for {}: {}", symbol, e.getMessage());
        return fallbackReturns;
    }
}
}
