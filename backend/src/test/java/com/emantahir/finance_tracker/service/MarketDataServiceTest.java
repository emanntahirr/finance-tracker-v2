package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

class MarketDataServiceTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private MarketDataService service;

    @BeforeEach
    void setUp() {
        service = new MarketDataService(restTemplate);
        ReflectionTestUtils.setField(service, "apiUrl", "https://example.test/query");
        ReflectionTestUtils.setField(service, "apiKey", "test");
        ReflectionTestUtils.setField(service, "cacheMinutes", 15L);
    }

    @Test
    void readsPriceFromGlobalQuote() {
        apiReturns(quote("246.54"));
        assertEquals(246.54, service.getStockPrice("IBM"));
    }

    @Test
    void unknownSymbolGivesNullNotAFakePrice() {
        apiReturns(Map.of("Global Quote", Map.of()));
        assertNull(service.getStockPrice("NOTREAL"));
    }

    @Test
    void rateLimitGivesNull() {
        apiReturns(Map.of("Information", "rate limit"));
        assertNull(service.getStockPrice("IBM"));
    }

    @Test
    void secondCallUsesCache() {
        apiReturns(quote("100.00"));
        service.getStockPrice("IBM");
        service.getStockPrice("ibm");
        verify(restTemplate, times(1)).getForObject(anyString(), eq(Map.class));
    }

    @Test
    void stalePriceIsUsedWhenApiIsThrottled() {
        apiReturns(quote("150.00"));
        service.getStockPrice("IBM");

        // cache expired and the api is now rate limiting us
        ReflectionTestUtils.setField(service, "cacheMinutes", 0L);
        apiReturns(Map.of("Note", "rate limit"));

        assertEquals(150.0, service.getStockPrice("IBM"));
    }

    @Test
    void clearingCacheFetchesAgain() {
        apiReturns(quote("100.00"));
        service.getStockPrice("IBM");
        service.clearCachedPrice("IBM");
        apiReturns(quote("101.00"));
        assertEquals(101.0, service.getStockPrice("IBM"));
    }

    @Test
    void returnsAreCalculatedOldestToNewest() {
        // api sends newest day first
        Map<String, Object> series = new LinkedHashMap<>();
        series.put("2026-11-03", Map.of("4. close", "121.00"));
        series.put("2026-11-02", Map.of("4. close", "110.00"));
        series.put("2026-11-01", Map.of("4. close", "100.00"));
        apiReturns(Map.of("Time Series (Daily)", series));

        List<Double> returns = service.getHistoricalReturns("IBM");

        assertEquals(2, returns.size());
        assertEquals(0.10, returns.get(0), 1e-9);
        assertEquals(0.10, returns.get(1), 1e-9);
    }

    private void apiReturns(Map<String, Object> body) {
        when(restTemplate.getForObject(anyString(), eq(Map.class))).thenReturn(body);
    }

    private Map<String, Object> quote(String price) {
        return Map.of("Global Quote", Map.of("01. symbol", "IBM", "05. price", price));
    }
}
