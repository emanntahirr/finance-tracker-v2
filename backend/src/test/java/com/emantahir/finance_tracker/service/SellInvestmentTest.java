package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.emantahir.finance_tracker.exception.PriceUnavailableException;
import com.emantahir.finance_tracker.model.Investment;
import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.Trade;
import com.emantahir.finance_tracker.model.Transaction;
import com.emantahir.finance_tracker.repository.InvestmentRepository;
import com.emantahir.finance_tracker.repository.TradeRepository;

class SellInvestmentTest {

    private final InvestmentRepository investmentRepository = mock(InvestmentRepository.class);
    private final MarketDataService marketDataService = mock(MarketDataService.class);
    private final CurrentUserService currentUserService = mock(CurrentUserService.class);
    private final TradeRepository tradeRepository = mock(TradeRepository.class);
    private final TransactionService transactionService = mock(TransactionService.class);

    private InvestmentService service;
    private Portfolio portfolio;
    private Investment oldLot;
    private Investment newLot;

    @BeforeEach
    void setUp() {
        portfolio = new Portfolio();
        portfolio.setId(1L);

        // bought 2 at 100 first, then 3 at 150
        oldLot = lot(2.0, 100.0, LocalDateTime.of(2026, 1, 1, 9, 0));
        newLot = lot(3.0, 150.0, LocalDateTime.of(2026, 6, 1, 9, 0));

        when(currentUserService.getPortfolio()).thenReturn(portfolio);
        when(investmentRepository.findByPortfolioAndSymbolOrderByPurchaseDateAscIdAsc(portfolio, "IBM"))
            .thenReturn(new ArrayList<>(List.of(oldLot, newLot)));
        when(marketDataService.getStockPrice("IBM")).thenReturn(200.0);
        when(tradeRepository.save(any(Trade.class))).thenAnswer(inv -> inv.getArgument(0));

        service = new InvestmentService(investmentRepository, marketDataService,
            currentUserService, tradeRepository, transactionService);
    }

    @Test
    void sellsOldestSharesFirst() {
        Trade trade = service.sell("ibm", 3.0);

        // 2 from the 100 lot and 1 from the 150 lot: cost 350, sold for 600
        assertEquals(250.0, trade.getRealisedProfitLoss());
        verify(investmentRepository).delete(oldLot);
        assertEquals(2.0, newLot.getShares());
        verify(investmentRepository).save(newLot);
    }

    @Test
    void partialSellOfOneLot() {
        Trade trade = service.sell("IBM", 1.0);

        assertEquals(100.0, trade.getRealisedProfitLoss());
        assertEquals(1.0, oldLot.getShares());
        verify(investmentRepository, never()).delete(any(Investment.class));
    }

    @Test
    void sellingEverythingRemovesAllLots() {
        Trade trade = service.sell("IBM", 5.0);

        assertEquals(1000.0 - 650.0, trade.getRealisedProfitLoss());
        verify(investmentRepository).delete(oldLot);
        verify(investmentRepository).delete(newLot);
    }

    @Test
    void sellingAtALossIsNegative() {
        when(marketDataService.getStockPrice("IBM")).thenReturn(90.0);
        Trade trade = service.sell("IBM", 2.0);
        assertEquals(-20.0, trade.getRealisedProfitLoss());
    }

    @Test
    void moneyGoesBackIntoBalance() {
        service.sell("IBM", 3.0);

        ArgumentCaptor<Transaction> income = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionService).addTransaction(income.capture());
        assertEquals(600.0, income.getValue().getAmount());
        assertEquals(InvestmentService.INVESTMENT_CATEGORY, income.getValue().getCategory());
    }

    @Test
    void cantSellMoreThanOwned() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.sell("IBM", 6.0));
        assertEquals("You only own 5 shares of IBM", e.getMessage());
        verify(transactionService, never()).addTransaction(any(Transaction.class));
    }

    @Test
    void cantSellSomethingNotOwned() {
        assertThrows(IllegalArgumentException.class, () -> service.sell("TSLA", 1.0));
    }

    @Test
    void noPriceMeansNoSale() {
        when(marketDataService.getStockPrice("IBM")).thenReturn(null);
        assertThrows(PriceUnavailableException.class, () -> service.sell("IBM", 1.0));
        verify(investmentRepository, never()).delete(any(Investment.class));
    }

    @Test
    void summarySplitsRealisedAndUnrealised() {
        // one earlier sale made 40, still holding both lots now priced at 200
        Trade pastSale = new Trade(portfolio, Trade.Side.SELL, "IBM", 1.0, 140.0);
        pastSale.setRealisedProfitLoss(40.0);
        Trade pastBuy = new Trade(portfolio, Trade.Side.BUY, "IBM", 1.0, 100.0);
        when(tradeRepository.findByPortfolioOrderByExecutedAtAsc(portfolio)).thenReturn(List.of(pastBuy, pastSale));
        when(investmentRepository.findByPortfolio(portfolio)).thenReturn(List.of(oldLot, newLot));

        Map<String, Double> summary = service.getPortfolioSummary();

        // holdings cost 650, worth 1000
        assertEquals(350.0, summary.get("unrealisedProfitLoss"));
        assertEquals(40.0, summary.get("realisedProfitLoss"));
        assertEquals(390.0, summary.get("totalProfitLoss"));
        assertEquals(1000.0, summary.get("totalMarketValue"));
    }

    private Investment lot(double shares, double price, LocalDateTime boughtAt) {
        Investment inv = new Investment();
        inv.setSymbol("IBM");
        inv.setShares(shares);
        inv.setPurchasePricePerShare(price);
        inv.setPurchaseDate(boughtAt);
        inv.setPortfolio(portfolio);
        return inv;
    }
}
