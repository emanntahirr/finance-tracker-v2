package com.emantahir.finance_tracker.model;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * one buy or sell in the simulator.
 * investments hold what you own now, trades are the full history
 */
@Entity
@Table(name = "trades")
@JsonIgnoreProperties("portfolio")
public class Trade {

    public enum Side { BUY, SELL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String symbol;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Side side;

    @Column(nullable = false)
    private Double shares;

    @Column(nullable = false)
    private Double pricePerShare;

    @Column(nullable = false)
    private LocalDateTime executedAt = LocalDateTime.now();

    // only set on sells: sale price minus what those shares cost
    private Double realisedProfitLoss;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_id", nullable = false)
    private Portfolio portfolio;

    public Trade() {}

    public Trade(Portfolio portfolio, Side side, String symbol, double shares, double pricePerShare) {
        this.portfolio = portfolio;
        this.side = side;
        this.symbol = symbol;
        this.shares = shares;
        this.pricePerShare = pricePerShare;
    }

    public Double getTotal() {
        return shares * pricePerShare;
    }

    public Long getId() {
        return id;
    }

    public String getSymbol() {
        return symbol;
    }

    public Side getSide() {
        return side;
    }

    public Double getShares() {
        return shares;
    }

    public Double getPricePerShare() {
        return pricePerShare;
    }

    public LocalDateTime getExecutedAt() {
        return executedAt;
    }

    public void setExecutedAt(LocalDateTime executedAt) {
        this.executedAt = executedAt;
    }

    public Double getRealisedProfitLoss() {
        return realisedProfitLoss;
    }

    public void setRealisedProfitLoss(Double realisedProfitLoss) {
        this.realisedProfitLoss = realisedProfitLoss;
    }

    public Portfolio getPortfolio() {
        return portfolio;
    }
}
