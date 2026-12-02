package com.emantahir.finance_tracker.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.Transaction;
import com.emantahir.finance_tracker.repository.TransactionRepository;


@Service
public class TransactionService {

    private final TransactionRepository repository;
    private final CurrentUserService currentUserService;


    public TransactionService(TransactionRepository repository,
        CurrentUserService currentUserService)
    {
        this.repository = repository;
        this.currentUserService = currentUserService;
    }
    /**
     * Fetches transactions only for the currently authenticated user's portfolio.
     * Keeps all transaction access scoped to the owner.
     */
    private List<Transaction> getAuthenticatedUserTransactions() {
        return repository.findByPortfolio(getCurrentUserPortfolio());
    }

    public List<Transaction> getAllTransactions() {
        return getAuthenticatedUserTransactions();
    }

    private Portfolio getCurrentUserPortfolio() {
        return currentUserService.getPortfolio();
    }
/**
     * Associates the transaction with the user's portfolio
     * so multi-user separation stays intact.
     */
public Transaction addTransaction(Transaction transaction) {
    
    Portfolio userPortfolio = getCurrentUserPortfolio();
    
    transaction.setPortfolio(userPortfolio);
    
    return repository.save(transaction);
}
    /**
     * Balance = income + (negative) expenses.
     * Uses DB aggregation for efficiency.
     */
    public double getBalance() {
        Portfolio portfolio = getCurrentUserPortfolio();

        double income = repository.sumIncomeByPortfolio(portfolio).orElse(0.0);

        double expenseRaw = repository.sumExpenseByPortfolio(portfolio).orElse(0.0);

        return income + expenseRaw;
    }
    /**
     * Returns simple breakdown used across dashboard widgets.
     */
    public Map<String, Double> getIncomeExpenseSummary() {

        Portfolio portfolio = getCurrentUserPortfolio();

        double income = repository.sumIncomeByPortfolio(portfolio).orElse(0.0);
        double expenseRaw = repository.sumExpenseByPortfolio(portfolio).orElse(0.0);

        double expense = Math.abs(expenseRaw);
        double balance = income + expenseRaw; // income + -ve expense

        Map<String, Double> summary = new HashMap<>();
        summary.put("income", income);
        summary.put("expenses", expense);
        summary.put("balance", balance);

        return summary;
    }
    
    /**
     * Filters only positive-amount transactions.
     * Cleaner than running multiple repo queries.
     */
    public List<Transaction> getIncomeTransactions() {
        List<Transaction> allTransactions = getAuthenticatedUserTransactions();
        List<Transaction> income = new ArrayList<>();

        for (Transaction t : allTransactions) {
            if (t.getAmount() > 0) {
                income.add(t);
            }
        }
        return income;
    }

    public List<Map<String, Object>> getMonthlySummaryForChart() {
        Portfolio portfolio = getCurrentUserPortfolio();

        List<Object[]> rawData = repository.findMonthlyIncomeExpenseSummary(portfolio);
        List<Map<String, Object>> chartData = new ArrayList<>();

        for (Object[] row : rawData) {
            String month = (String) row[0];
            Double income = (Double) row[1];
            Double expenseRaw = (Double) row[2];
            
            Map<String, Object> monthData = new LinkedHashMap<>();
            monthData.put("month", month);
            // Expense is returned as negative from the query, convert to positive for chart
            monthData.put("income", income != null ? income : 0.0);
            monthData.put("expense", expenseRaw != null ? Math.abs(expenseRaw) : 0.0);
            
            chartData.add(monthData);
        }

        return chartData;
    }
}