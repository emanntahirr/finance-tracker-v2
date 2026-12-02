package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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

class InvestmentOwnershipTest {

    private final InvestmentRepository investmentRepository = mock(InvestmentRepository.class);
    private final MarketDataService marketDataService = mock(MarketDataService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PortfolioRepository portfolioRepository = mock(PortfolioRepository.class);
    private final SecurityUtil securityUtil = mock(SecurityUtil.class);

    private InvestmentService service;

    @BeforeEach
    void setUp() {
        User eman = new User();
        Portfolio emansPortfolio = portfolio(1L);
        Portfolio someoneElses = portfolio(2L);

        when(securityUtil.getCurrentUserUsername()).thenReturn("eman");
        when(userRepository.findByUsernameIgnoreCase("eman")).thenReturn(Optional.of(eman));
        when(portfolioRepository.findByUser(eman)).thenReturn(Optional.of(emansPortfolio));
        when(investmentRepository.findById(10L)).thenReturn(Optional.of(holding(emansPortfolio)));
        when(investmentRepository.findById(20L)).thenReturn(Optional.of(holding(someoneElses)));
        when(investmentRepository.save(any(Investment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(marketDataService.getStockPrice(anyString())).thenReturn(120.0);

        service = new InvestmentService(investmentRepository, marketDataService,
            userRepository, portfolioRepository, securityUtil);
    }

    @Test
    void canRefreshOwnInvestment() {
        Investment refreshed = service.refreshInvestment(10L);
        assertEquals(120.0, refreshed.getCurrentPricePerShare());
    }

    @Test
    void cannotRefreshSomeoneElsesInvestment() {
        assertThrows(RuntimeException.class, () -> service.refreshInvestment(20L));
        verify(investmentRepository, never()).save(any(Investment.class));
    }

    private Portfolio portfolio(Long id) {
        Portfolio p = new Portfolio();
        p.setId(id);
        return p;
    }

    private Investment holding(Portfolio portfolio) {
        Investment inv = new Investment();
        inv.setSymbol("IBM");
        inv.setShares(1.0);
        inv.setPurchasePricePerShare(100.0);
        inv.setPortfolio(portfolio);
        return inv;
    }
}
