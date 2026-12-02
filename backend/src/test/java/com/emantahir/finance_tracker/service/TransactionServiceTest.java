package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.Transaction;
import com.emantahir.finance_tracker.model.User;
import com.emantahir.finance_tracker.repository.PortfolioRepository;
import com.emantahir.finance_tracker.repository.TransactionRepository;
import com.emantahir.finance_tracker.repository.UserRepository;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TransactionServiceTest {

    @Autowired private TransactionService service;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PortfolioRepository portfolioRepository;

    @MockBean private CurrentUserService currentUserService;

    private Portfolio mine;
    private Portfolio someoneElses;

    @BeforeEach
    void setUp() {
        mine = portfolioFor("eman");
        someoneElses = portfolioFor("other");
        when(currentUserService.getPortfolio()).thenReturn(mine);
    }

    @Test
    void emptyPortfolioIsAllZero() {
        Map<String, Double> summary = service.getIncomeExpenseSummary();
        assertEquals(0.0, summary.get("income"));
        assertEquals(0.0, summary.get("expenses"));
        assertEquals(0.0, summary.get("balance"));
        assertEquals(0.0, service.getBalance());
    }

    @Test
    void balanceIsIncomeMinusExpenses() {
        add(mine, 1200, "pay", "2026-11-01");
        add(mine, -400, "rent", "2026-11-02");
        add(mine, -35.50, "food", "2026-11-03");

        Map<String, Double> summary = service.getIncomeExpenseSummary();
        assertEquals(1200.0, summary.get("income"));
        assertEquals(435.5, summary.get("expenses"));
        assertEquals(764.5, summary.get("balance"));
        assertEquals(764.5, service.getBalance());
    }

    @Test
    void otherUsersTransactionsDontCount() {
        add(mine, 100, "pay", "2026-11-01");
        add(someoneElses, 5000, "pay", "2026-11-01");

        assertEquals(100.0, service.getBalance());
        assertEquals(1, service.getAllTransactions().size());
    }

    @Test
    void incomeOnlyIncludesPositiveAmounts() {
        add(mine, 100, "pay", "2026-11-01");
        add(mine, -20, "food", "2026-11-02");

        List<Transaction> income = service.getIncomeTransactions();
        assertEquals(1, income.size());
        assertTrue(income.get(0).getAmount() > 0);
    }

    @Test
    void addTransactionGoesToCurrentUsersPortfolio() {
        Transaction saved = service.addTransaction(new Transaction(50, "gift", LocalDate.of(2026, 11, 5)));
        assertEquals(mine.getId(), saved.getPortfolio().getId());
    }

    @Test
    void monthlySummaryGroupsByMonth() {
        add(mine, 100, "pay", "2026-10-01");
        add(mine, -20, "food", "2026-10-15");
        add(mine, -30, "food", "2026-11-02");

        List<Map<String, Object>> months = service.getMonthlySummaryForChart();

        assertEquals(2, months.size());
        assertEquals("2026-10", months.get(0).get("month"));
        assertEquals(100.0, months.get(0).get("income"));
        assertEquals(20.0, months.get(0).get("expense"));
        assertEquals("2026-11", months.get(1).get("month"));
        assertEquals(30.0, months.get(1).get("expense"));
    }

    private Portfolio portfolioFor(String username) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@test.com");
        user.setPassword("x");
        userRepository.save(user);

        Portfolio portfolio = new Portfolio();
        portfolio.setUser(user);
        portfolio.setName("Primary Portfolio");
        return portfolioRepository.save(portfolio);
    }

    private void add(Portfolio portfolio, double amount, String category, String date) {
        Transaction t = new Transaction(amount, category, LocalDate.parse(date));
        t.setPortfolio(portfolio);
        transactionRepository.save(t);
    }
}
