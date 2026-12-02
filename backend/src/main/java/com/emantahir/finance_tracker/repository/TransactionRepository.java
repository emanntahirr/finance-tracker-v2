package com.emantahir.finance_tracker.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.data.repository.query.Param;

import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.Transaction;


@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findByPortfolio(Portfolio portfolio);
    List<Transaction> findByPortfolioAndAmountLessThan(Portfolio portfolio, Double amount);

    // query to calculate toalal income of +ve amounts
    @Query("SELECT SUM(t.amount) FROM Transaction t WHERE t.portfolio = :portfolio AND t.amount >0")
    Optional<Double> sumIncomeByPortfolio(Portfolio portfolio);

    // query to calculate total expense of -ve amounts
    @Query("SELECT SUM(t.amount) FROM Transaction t WHERE t.portfolio = :portfolio AND t.amount <0")
    Optional<Double> sumExpenseByPortfolio(Portfolio portfolio);

    @Query("SELECT YEAR(t.date), MONTH(t.date), " +
        "COALESCE(SUM(CASE WHEN t.amount > 0 THEN t.amount ELSE 0 END), 0), " +
        "COALESCE(SUM(CASE WHEN t.amount < 0 THEN ABS(t.amount) ELSE 0 END), 0) " +
        "FROM Transaction t " +
        "WHERE t.portfolio = :portfolio " +
        "GROUP BY YEAR(t.date), MONTH(t.date) " +
        "ORDER BY YEAR(t.date), MONTH(t.date)")
    List<Object[]> findMonthlyTotals(@Param("portfolio") Portfolio portfolio);

    // rows of [month "yyyy-MM", income, expense]
    // built from YEAR/MONTH because DATE_FORMAT only exists in MySQL
    default List<Object[]> findMonthlyIncomeExpenseSummary(Portfolio portfolio) {
        return findMonthlyTotals(portfolio).stream()
            .map(row -> new Object[] {
                String.format("%d-%02d", ((Number) row[0]).intValue(), ((Number) row[1]).intValue()),
                ((Number) row[2]).doubleValue(),
                ((Number) row[3]).doubleValue()
            })
            .toList();
    }
}
//empty bag