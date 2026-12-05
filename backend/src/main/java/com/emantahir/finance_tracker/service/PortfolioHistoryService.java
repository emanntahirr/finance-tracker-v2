package com.emantahir.finance_tracker.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

import org.springframework.stereotype.Service;

import com.emantahir.finance_tracker.model.Trade;
import com.emantahir.finance_tracker.repository.TradeRepository;

/**
 * rebuilds what the portfolio was worth on each day from the trade history
 * and daily closing prices, so nothing has to be stored per day
 */
@Service
public class PortfolioHistoryService {

    private final TradeRepository tradeRepository;
    private final MarketDataService marketDataService;
    private final CurrentUserService currentUserService;

    public PortfolioHistoryService(TradeRepository tradeRepository,
        MarketDataService marketDataService,
        CurrentUserService currentUserService)
    {
        this.tradeRepository = tradeRepository;
        this.marketDataService = marketDataService;
        this.currentUserService = currentUserService;
    }

    public List<Map<String, Object>> getHistory() {
        return getHistory(LocalDate.now());
    }

    /**
     * one point per day from the first trade until today:
     * value = shares held that day * that day's close, invested = money put in minus money taken out
     */
    public List<Map<String, Object>> getHistory(LocalDate today) {
        List<Trade> trades = tradeRepository.findByPortfolioOrderByExecutedAtAsc(currentUserService.getPortfolio());
        List<Map<String, Object>> history = new ArrayList<>();
        if (trades.isEmpty()) {
            return history;
        }

        Map<String, NavigableMap<LocalDate, Double>> closesBySymbol = new HashMap<>();
        for (Trade trade : trades) {
            closesBySymbol.computeIfAbsent(trade.getSymbol(), marketDataService::getDailyCloses);
        }

        Map<String, Double> sharesHeld = new HashMap<>();
        // last price we know for each symbol, starts at the trade price until we have a close
        Map<String, Double> lastPrice = new HashMap<>();
        double invested = 0;

        Iterator<Trade> next = trades.iterator();
        Trade pending = next.next();

        for (LocalDate day = pending.getExecutedAt().toLocalDate(); !day.isAfter(today); day = day.plusDays(1)) {
            // apply every trade made on this day
            while (pending != null && !pending.getExecutedAt().toLocalDate().isAfter(day)) {
                double signedShares = pending.getSide() == Trade.Side.BUY ? pending.getShares() : -pending.getShares();
                sharesHeld.merge(pending.getSymbol(), signedShares, Double::sum);
                invested += pending.getSide() == Trade.Side.BUY ? pending.getTotal() : -pending.getTotal();
                lastPrice.putIfAbsent(pending.getSymbol(), pending.getPricePerShare());
                pending = next.hasNext() ? next.next() : null;
            }

            double value = 0;
            for (Map.Entry<String, Double> holding : sharesHeld.entrySet()) {
                Double close = closesBySymbol.get(holding.getKey()).get(day);
                if (close != null) {
                    lastPrice.put(holding.getKey(), close);
                }
                // weekends and holidays have no close so the last known price carries over
                value += holding.getValue() * lastPrice.get(holding.getKey());
            }

            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", day.toString());
            point.put("value", round(value));
            point.put("invested", round(invested));
            history.add(point);
        }
        return history;
    }

    private double round(double amount) {
        return Math.round(amount * 100) / 100.0;
    }
}
