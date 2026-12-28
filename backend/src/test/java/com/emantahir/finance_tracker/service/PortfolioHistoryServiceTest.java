package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.Trade;
import com.emantahir.finance_tracker.repository.TradeRepository;

class PortfolioHistoryServiceTest {

    private final TradeRepository tradeRepository = mock(TradeRepository.class);
    private final MarketDataService marketDataService = mock(MarketDataService.class);
    private final CurrentUserService currentUserService = mock(CurrentUserService.class);

    private PortfolioHistoryService service;
    private Portfolio portfolio;

    // mon 2 nov to fri 6 nov 2026, then a weekend
    private static final LocalDate MON = LocalDate.of(2026, 11, 2);

    @BeforeEach
    void setUp() {
        portfolio = new Portfolio();
        when(currentUserService.getPortfolio()).thenReturn(portfolio);

        TreeMap<LocalDate, Double> ibm = new TreeMap<>();
        ibm.put(MON, 100.0);
        ibm.put(MON.plusDays(1), 110.0);
        ibm.put(MON.plusDays(2), 120.0);
        ibm.put(MON.plusDays(3), 90.0);
        ibm.put(MON.plusDays(4), 100.0);
        when(marketDataService.getDailyCloses("IBM")).thenReturn(ibm);

        service = new PortfolioHistoryService(tradeRepository, marketDataService, currentUserService);
    }

    @Test
    void noTradesMeansNoHistory() {
        when(tradeRepository.findByPortfolioOrderByExecutedAtAsc(portfolio)).thenReturn(List.of());
        assertTrue(service.getHistory(MON).isEmpty());
    }

    @Test
    void valueFollowsDailyCloses() {
        trades(trade(Trade.Side.BUY, 2.0, 100.0, MON));

        List<Map<String, Object>> history = service.getHistory(MON.plusDays(4));

        assertEquals(5, history.size());
        assertEquals("2026-11-02", history.get(0).get("date"));
        assertEquals(200.0, history.get(0).get("value"));
        assertEquals(240.0, history.get(2).get("value"));
        assertEquals(180.0, history.get(3).get("value"));
        assertEquals(200.0, history.get(4).get("invested"));
    }

    @Test
    void weekendCarriesFridaysPrice() {
        trades(trade(Trade.Side.BUY, 1.0, 100.0, MON));

        List<Map<String, Object>> history = service.getHistory(MON.plusDays(6));

        assertEquals(100.0, history.get(5).get("value"));
        assertEquals(100.0, history.get(6).get("value"));
    }

    @Test
    void sellingReducesHoldingAndInvested() {
        trades(
            trade(Trade.Side.BUY, 2.0, 100.0, MON),
            trade(Trade.Side.SELL, 1.0, 120.0, MON.plusDays(2))
        );

        List<Map<String, Object>> history = service.getHistory(MON.plusDays(3));

        // after the sell only 1 share is left, worth 90 on thursday
        assertEquals(90.0, history.get(3).get("value"));
        assertEquals(80.0, history.get(3).get("invested"));
    }

    @Test
    void usesTradePriceWhenNoCloseYet() {
        when(marketDataService.getDailyCloses("IBM")).thenReturn(new TreeMap<>());
        trades(trade(Trade.Side.BUY, 3.0, 50.0, MON));

        assertEquals(150.0, service.getHistory(MON).get(0).get("value"));
    }

    private void trades(Trade... trades) {
        when(tradeRepository.findByPortfolioOrderByExecutedAtAsc(portfolio)).thenReturn(List.of(trades));
    }

    private Trade trade(Trade.Side side, double shares, double price, LocalDate day) {
        Trade trade = new Trade(portfolio, side, "IBM", shares, price);
        trade.setExecutedAt(LocalDateTime.of(day, LocalTime.NOON));
        return trade;
    }
}
