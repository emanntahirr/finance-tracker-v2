package com.emantahir.finance_tracker.service;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.emantahir.finance_tracker.exception.NotFoundException;
import com.emantahir.finance_tracker.exception.PriceUnavailableException;
import com.emantahir.finance_tracker.model.Investment;
import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.Trade;
import com.emantahir.finance_tracker.model.Transaction;
import com.emantahir.finance_tracker.repository.InvestmentRepository;
import com.emantahir.finance_tracker.repository.TradeRepository;
import com.emantahir.finance_tracker.util.RiskCalculator;

@Service
public class InvestmentService {

    // category used for money moving between your balance and investments
    public static final String INVESTMENT_CATEGORY = "Investment";

    // shares are doubles so allow for tiny rounding errors when comparing
    private static final double SHARE_TOLERANCE = 1e-9;

    private final InvestmentRepository investmentRepository;
    private final MarketDataService marketDataService;
    private final CurrentUserService currentUserService;
    private final TradeRepository tradeRepository;
    private final TransactionService transactionService;

    public InvestmentService(
        InvestmentRepository investmentRepository,
        MarketDataService marketDataService,
        CurrentUserService currentUserService,
        TradeRepository tradeRepository,
        TransactionService transactionService)

        {
        this.investmentRepository = investmentRepository;
        this.marketDataService = marketDataService;
        this.currentUserService = currentUserService;
        this.tradeRepository = tradeRepository;
        this.transactionService = transactionService;
    }
    /**
     * useful for when frontend wants up to date data immediately
     * dont need to wait for caching intervals
     */
    public void forceRefresh() {
        for (Investment inv : investmentRepository.findByPortfolio(getCurrentUserPortfolio())) {
            marketDataService.clearCachedPrice(inv.getSymbol());
        }
    }

    /**
     * helper to fetch the logged in users portfolio
     */
    private Portfolio getCurrentUserPortfolio() {
        return currentUserService.getPortfolio();
    }

    // the purchase, the trade and the money leaving your balance all succeed or none do
    @Transactional
    public Investment createInvestment(Investment investment) {
        if (investment.getShares() == null || investment.getShares() <= 0) {
            throw new IllegalArgumentException("Shares must be more than 0");
        }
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
        // you can only invest money you've actually saved
        double cost = investment.getShares() * currentPrice;
        double balance = transactionService.getBalance();
        if (cost > balance) {
            throw new IllegalArgumentException(String.format(
                "Not enough saved to buy this. It costs £%.2f and your balance is £%.2f", cost, balance));
        }

        investment.setPurchasePricePerShare(currentPrice);
        investment.setCurrentPricePerShare(currentPrice);
        transactionService.addTransaction(new Transaction(-cost, INVESTMENT_CATEGORY, LocalDate.now()));

        Investment saved = investmentRepository.save(investment);
        tradeRepository.save(new Trade(saved.getPortfolio(), Trade.Side.BUY, symbol, saved.getShares(), currentPrice));
        return saved;
    }


    /**
     * sells shares of a symbol, using up the oldest purchases first (FIFO).
     * the money goes back into your balance and the profit or loss is locked in on the trade
     */
    @Transactional
    public Trade sell(String symbol, double shares) {
        if (shares <= 0) {
            throw new IllegalArgumentException("Shares must be more than 0");
        }
        symbol = symbol.trim().toUpperCase();
        Portfolio portfolio = getCurrentUserPortfolio();

        List<Investment> lots = investmentRepository.findByPortfolioAndSymbolOrderByPurchaseDateAscIdAsc(portfolio, symbol);
        double owned = lots.stream().mapToDouble(Investment::getShares).sum();
        if (shares > owned + SHARE_TOLERANCE) {
            throw new IllegalArgumentException(String.format("You only own %s shares of %s", formatShares(owned), symbol));
        }

        Double price = marketDataService.getStockPrice(symbol);
        if (price == null) {
            throw new PriceUnavailableException("Couldn't get a live price for " + symbol + ". Try again in a minute.");
        }

        // walk through the lots oldest first until we've sold enough
        double remaining = shares;
        double costOfSharesSold = 0;
        for (Investment lot : lots) {
            if (remaining <= SHARE_TOLERANCE) break;

            double take = Math.min(lot.getShares(), remaining);
            costOfSharesSold += take * lot.getPurchasePricePerShare();
            remaining -= take;

            double left = lot.getShares() - take;
            if (left <= SHARE_TOLERANCE) {
                investmentRepository.delete(lot);
            } else {
                lot.setShares(left);
                investmentRepository.save(lot);
            }
        }

        double proceeds = shares * price;
        transactionService.addTransaction(new Transaction(proceeds, INVESTMENT_CATEGORY, LocalDate.now()));

        Trade trade = new Trade(portfolio, Trade.Side.SELL, symbol, shares, price);
        trade.setRealisedProfitLoss(proceeds - costOfSharesSold);
        return tradeRepository.save(trade);
    }

    private String formatShares(double shares) {
        return shares == Math.floor(shares) ? String.valueOf((long) shares) : String.valueOf(shares);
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

        // unrealised: what you'd make selling everything now. realised: already locked in by past sells
        Double unrealisedProfitLoss = totalMarketValue - totalCostBasis;
        Double realisedProfitLoss = tradeRepository.findByPortfolioOrderByExecutedAtAsc(getCurrentUserPortfolio()).stream()
            .map(Trade::getRealisedProfitLoss)
            .filter(pl -> pl != null)
            .mapToDouble(Double::doubleValue)
            .sum();

        Map<String, Double> summary = new HashMap<>();
        summary.put("totalMarketValue", totalMarketValue);
        summary.put("totalCommittedCapital", totalCostBasis);
        summary.put("unrealisedProfitLoss", unrealisedProfitLoss);
        summary.put("realisedProfitLoss", realisedProfitLoss);
        summary.put("totalProfitLoss", unrealisedProfitLoss + realisedProfitLoss);
        
        // percentage change on what you currently hold
        Double percentageChange = (totalCostBasis > 0)
            ? (unrealisedProfitLoss / totalCostBasis) * 100
            : 0.0;
            
        summary.put("percentageChange", percentageChange);

        return summary;
    }

    public Map<String, Double> getAssetAllocationSummary() {
        // prices are cached in MarketDataService so this doesnt hit the api every time
        Map<String, Double> assetAllocation = new HashMap<>();

        for (Investment investment : getAllInvestments()) {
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
    // newest first, for the trade history list
    public List<Trade> getTrades() {
        return tradeRepository.findByPortfolioOrderByExecutedAtDesc(getCurrentUserPortfolio());
    }

    public Investment getInvestmentById(Long id) {
        Portfolio portfolio = getCurrentUserPortfolio();
        // ensures user-specific access control at the data level.

        return investmentRepository.findById(id)
            .filter(inv -> inv.getPortfolio().getId().equals(portfolio.getId()))
            .orElseThrow(() -> new NotFoundException("Investment not found or not owned by user"));
    }
}
