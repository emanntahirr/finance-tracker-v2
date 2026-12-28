package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

class CreateInvestmentTest {

    private final InvestmentRepository investmentRepository = mock(InvestmentRepository.class);
    private final MarketDataService marketDataService = mock(MarketDataService.class);
    private final CurrentUserService currentUserService = mock(CurrentUserService.class);
    private final TradeRepository tradeRepository = mock(TradeRepository.class);
    private final TransactionService transactionService = mock(TransactionService.class);

    private InvestmentService service;
    private Portfolio portfolio;

    @BeforeEach
    void setUp() {
        portfolio = new Portfolio();
        portfolio.setId(1L);

        when(currentUserService.getPortfolio()).thenReturn(portfolio);
        when(marketDataService.getStockPrice("IBM")).thenReturn(250.0);
        when(transactionService.getBalance()).thenReturn(1000.0);
        when(investmentRepository.save(any(Investment.class))).thenAnswer(inv -> inv.getArgument(0));

        service = new InvestmentService(investmentRepository, marketDataService, currentUserService, tradeRepository, transactionService);
    }

    @Test
    void newInvestmentBelongsToCurrentUsersPortfolio() {
        Investment saved = service.createInvestment(buy("IBM", 2.0));
        assertSame(portfolio, saved.getPortfolio());
    }

    @Test
    void symbolIsSavedInUppercase() {
        Investment saved = service.createInvestment(buy("ibm", 2.0));
        assertEquals("IBM", saved.getSymbol());
    }

    @Test
    void boughtAtCurrentPrice() {
        Investment saved = service.createInvestment(buy("IBM", 2.0));
        assertEquals(250.0, saved.getPurchasePricePerShare());
        assertEquals(500.0, saved.getTotalCostBasis());
        assertEquals(0.0, saved.getProfitLoss());
    }

    @Test
    void buyIsRecordedAsATrade() {
        service.createInvestment(buy("IBM", 2.0));

        ArgumentCaptor<Trade> trade = ArgumentCaptor.forClass(Trade.class);
        verify(tradeRepository).save(trade.capture());
        assertEquals(Trade.Side.BUY, trade.getValue().getSide());
        assertEquals("IBM", trade.getValue().getSymbol());
        assertEquals(500.0, trade.getValue().getTotal());
    }

    @Test
    void cantSpendMoreThanSaved() {
        when(transactionService.getBalance()).thenReturn(499.99);

        assertThrows(IllegalArgumentException.class, () -> service.createInvestment(buy("IBM", 2.0)));
        verify(investmentRepository, never()).save(any(Investment.class));
        verify(transactionService, never()).addTransaction(any(Transaction.class));
    }

    @Test
    void buyingTakesMoneyFromBalance() {
        service.createInvestment(buy("IBM", 2.0));

        ArgumentCaptor<Transaction> expense = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionService).addTransaction(expense.capture());
        assertEquals(-500.0, expense.getValue().getAmount());
        assertEquals(InvestmentService.INVESTMENT_CATEGORY, expense.getValue().getCategory());
    }

    @Test
    void sharesMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> service.createInvestment(buy("IBM", 0.0)));
        assertThrows(IllegalArgumentException.class, () -> service.createInvestment(buy("IBM", -1.0)));
    }

    @Test
    void noPriceMeansNoPurchase() {
        when(marketDataService.getStockPrice("NOTREAL")).thenReturn(null);
        assertThrows(PriceUnavailableException.class, () -> service.createInvestment(buy("NOTREAL", 1.0)));
        verify(investmentRepository, never()).save(any(Investment.class));
    }

    private Investment buy(String symbol, double shares) {
        Investment investment = new Investment();
        investment.setSymbol(symbol);
        investment.setShares(shares);
        return investment;
    }
}
