package com.emantahir.finance_tracker.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.emantahir.finance_tracker.model.Portfolio;
import com.emantahir.finance_tracker.model.Trade;

@Repository
public interface TradeRepository extends JpaRepository<Trade, Long> {

    List<Trade> findByPortfolioOrderByExecutedAtDesc(Portfolio portfolio);

    List<Trade> findByPortfolioOrderByExecutedAtAsc(Portfolio portfolio);
}
