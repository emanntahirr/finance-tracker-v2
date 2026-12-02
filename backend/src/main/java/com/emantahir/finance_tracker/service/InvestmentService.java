package com.emantahir.finance_tracker.service;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Service;

import com.emantahir.finance_tracker.exception.NotFoundException;
import com.emantahir.finance_tracker.exception.PriceUnavailableException;
import com.emantahir.finance_tracker.model.Investment;
import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.repository.InvestmentRepository;
import com.emantahir.finance_tracker.util.RiskCalculator;

@Service
public class InvestmentService {

    private final InvestmentRepository investmentRepository;
    private final MarketDataService marketDataService;
    private final CurrentUserService currentUserService;

    // tracks global refresh time used for caching expensive API calls
    private final AtomicReference<Instant> lastRefreshTime = new AtomicReference<>(Instant.EPOCH);
    private final ConcurrentMap<String, Instant> userLastRefresh = new ConcurrentHashMap<>();

    public InvestmentService(
        InvestmentRepository investmentRepository,
        MarketDataService marketDataService,
        CurrentUserService currentUserService)

        {
        this.investmentRepository = investmentRepository;
        this.marketDataService = marketDataService;
        this.currentUserService = currentUserService;
    }
    /**
     * useful for when frontend wants up to date data immediately
     * dont need to wait for caching intervals
     */
    public void forceRefresh() {
    String username = currentUserService.getUsername();
    refreshAllInvestments();
    userLastRefresh.put(username, Instant.now());
}

    /**
     * helper to fetch the logged in users portfolio
     */
    private Portfolio getCurrentUserPortfolio() {
        return currentUserService.getPortfolio();
    }

    public Investment createInvestment(Investment investment) {
        // make sure symbol is consistent and uppercased
        String symbol = investment.getSymbol().toUpperCase();
        investment.setSymbol(symbol);
        investment.setPortfolio(getCurrentUserPortfolio());

        // never buy at a made up price
        Double currentPrice = marketDataService.getStockPrice(symbol);
        if (currentPrice == null) {
            throw new PriceUnavailableException("Couldn't get a live price for " + symbol
                + ". Check the symbol or try again in a minute.");
        }
        investment.setPurchasePricePerShare(currentPrice);
        investment.setCurrentPricePerShare(currentPrice);

        return investmentRepository.save(investment);
    }


    public List<Investment> getAllInvestments() {
        List<Investment> investments = investmentRepository.findByPortfolio(getCurrentUserPortfolio());
        for (Investment inv : investments) {
            applyLatestPrice(inv);
        }
        return investments;
    }

    // if api fails, fall back to purchase price
    private void applyLatestPrice(Investment inv) {
        Double latestPrice = marketDataService.getStockPrice(inv.getSymbol());
        if (latestPrice == null || latestPrice <= 0) {
            latestPrice = inv.getPurchasePricePerShare();
        }
        inv.setCurrentPricePerShare(latestPrice);
    }

    public Investment refreshInvestment(Long id) {
        //refressh only investment selected by user
        Investment investment = getInvestmentById(id);

        marketDataService.clearCachedPrice(investment.getSymbol());
        applyLatestPrice(investment);

        return investmentRepository.save(investment);
    }
// just for now reusing getAllInvestments() to refresh everything
    public List<Investment> refreshAllInvestments() {
        return getAllInvestments();
}

    public Map<String, Double> getPortfolioSummary() {
        List<Investment> investments = refreshAllInvestments();

        Double totalMarketValue = 0.0;
        Double totalCostBasis = 0.0;

        for (Investment investment : investments) {
            totalCostBasis += investment.getTotalCostBasis();

            if (investment.getCurrentValue() != null) {
                totalMarketValue += investment.getCurrentValue();
            }
        }

        Double totalProfitLoss = totalMarketValue - totalCostBasis;
        
        Map<String, Double> summary = new HashMap<>();
        summary.put("totalMarketValue", totalMarketValue);
        summary.put("totalCommittedCapital", totalCostBasis);
        summary.put("totalProfitLoss", totalProfitLoss);
        
        // Calculate percentage change
        Double percentageChange = (totalCostBasis > 0)
            ? (totalProfitLoss / totalCostBasis) * 100
            : 0.0;
            
        summary.put("percentageChange", percentageChange);

        return summary;
    }

    public Map<String, Double> getAssetAllocationSummary() {
    String username = currentUserService.getUsername();
    Instant now = Instant.now();

    Instant lastRefresh = userLastRefresh.getOrDefault(username, Instant.EPOCH);

    boolean shouldRefresh = Duration.between(lastRefresh, now).toMinutes() > 60;

    List<Investment> investments;

    if (shouldRefresh) {
        System.out.println("Refreshing investments for " + username);
        investments = refreshAllInvestments();
        userLastRefresh.put(username, now);
    } else {
        System.out.println("Using cached investments for " + username);
        investments = getAllInvestments();
    }

    Map<String, Double> assetAllocation = new HashMap<>();

    for (Investment investment : investments) {
        String symbol = investment.getSymbol();
        Double currentValue = investment.getCurrentValue();

        if (currentValue != null && currentValue > 0) {
            assetAllocation.merge(symbol, currentValue, Double::sum);
            }
        }
        return assetAllocation;
    }

    public String calculateRiskForInvestment(Investment investment) {
        // using historical returns to approximate volatility.
        List<Double> pastReturns = marketDataService.getHistoricalReturns(investment.getSymbol());

        double volatility =  RiskCalculator.calculateVolatility(pastReturns);
        String riskLevel = RiskCalculator.classifyRisk(volatility);

        investment.setRiskLevel(riskLevel);
        investmentRepository.save(investment);

        return riskLevel;
    }
    public Investment getInvestmentById(Long id) {
        Portfolio portfolio = getCurrentUserPortfolio();
        // ensures user-specific access control at the data level.

        return investmentRepository.findById(id)
            .filter(inv -> inv.getPortfolio().getId().equals(portfolio.getId()))
            .orElseThrow(() -> new NotFoundException("Investment not found or not owned by user"));
    }
}
