package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.emantahir.finance_tracker.model.Investment;
import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.User;
import com.emantahir.finance_tracker.repository.InvestmentRepository;
import com.emantahir.finance_tracker.repository.PortfolioRepository;
import com.emantahir.finance_tracker.repository.UserRepository;
import com.emantahir.finance_tracker.util.SecurityUtil;

class CreateInvestmentTest {

    private final InvestmentRepository investmentRepository = mock(InvestmentRepository.class);
    private final MarketDataService marketDataService = mock(MarketDataService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PortfolioRepository portfolioRepository = mock(PortfolioRepository.class);
    private final SecurityUtil securityUtil = mock(SecurityUtil.class);

    private InvestmentService service;
    private Portfolio portfolio;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setUsername("eman");
        portfolio = new Portfolio();
        portfolio.setId(1L);
        portfolio.setUser(user);

        when(securityUtil.getCurrentUserUsername()).thenReturn("eman");
        when(userRepository.findByUsernameIgnoreCase("eman")).thenReturn(Optional.of(user));
        when(portfolioRepository.findByUser(user)).thenReturn(Optional.of(portfolio));
        when(marketDataService.getStockPrice("IBM")).thenReturn(250.0);
        when(investmentRepository.save(any(Investment.class))).thenAnswer(inv -> inv.getArgument(0));

        service = new InvestmentService(investmentRepository, marketDataService,
            userRepository, portfolioRepository, securityUtil);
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

    private Investment buy(String symbol, double shares) {
        Investment investment = new Investment();
        investment.setSymbol(symbol);
        investment.setShares(shares);
        return investment;
    }
}
