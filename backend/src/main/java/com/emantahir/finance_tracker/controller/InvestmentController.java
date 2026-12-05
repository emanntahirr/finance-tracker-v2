package com.emantahir.finance_tracker.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.emantahir.finance_tracker.dto.SellRequest;
import com.emantahir.finance_tracker.model.Investment;
import com.emantahir.finance_tracker.model.Trade;
import com.emantahir.finance_tracker.service.InvestmentService;
import com.emantahir.finance_tracker.service.PortfolioHistoryService;

@RestController
@RequestMapping("/api/investments")
public class InvestmentController {

    private final InvestmentService investmentService;
    private final PortfolioHistoryService portfolioHistoryService;

    public InvestmentController(InvestmentService investmentService, PortfolioHistoryService portfolioHistoryService) {
        this.investmentService = investmentService;
        this.portfolioHistoryService = portfolioHistoryService;
    }

    @PostMapping
    public ResponseEntity<Investment> createInvestment(@RequestBody Investment investment) {
        Investment newInvestment = investmentService.createInvestment(investment);
        return ResponseEntity.ok(newInvestment);
    }

    @PostMapping("/sell")
    public ResponseEntity<Trade> sell(@RequestBody @Valid SellRequest request) {
        return ResponseEntity.ok(investmentService.sell(request.getSymbol(), request.getShares()));
    }

    @GetMapping("/history")
    public List<Map<String, Object>> getHistory() {
        return portfolioHistoryService.getHistory();
    }

    @GetMapping("/trades")
    public List<Trade> getTrades() {
        return investmentService.getTrades();
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Double>> getPortfolioSummary() {
        Map<String, Double> summary = investmentService.getPortfolioSummary();
        return ResponseEntity.ok(summary);
    }

    @GetMapping
    public List<Investment> getInvestments() {
        return investmentService.getAllInvestments();
    }

    @PutMapping("/{id}/refresh")
    public Investment refreshInvestment(@PathVariable Long id) {
        return investmentService.refreshInvestment(id);
    }
    @PutMapping("/refresh-all")
    public List<Investment> refreshAll() {
        return investmentService.refreshAllInvestments();
    }

    @GetMapping("/allocation-summary/refresh")
    public ResponseEntity<Map<String, Double>> forceRefreshAllocation() {
        investmentService.forceRefresh();
        return ResponseEntity.ok(investmentService.getAssetAllocationSummary());
    }

    /**
     * - some investment may not havd calculated yet
     * - if risk is missing compute on demand
     * - error handling here will keep service layer clean.
     */
    @GetMapping("/{id}/risk")
    public ResponseEntity<Map<String, String>> getInvestmentRisk(@PathVariable Long id) {
        // missing investment throws NotFoundException which the global handler turns into a 404
        Investment investment = investmentService.getInvestmentById(id);
        String risk = investment.getRiskLevel();
        if (risk == null || risk.isEmpty()) {
            //backup to calculate risk if it hasnt been computed
            risk = investmentService.calculateRiskForInvestment(investment);
        }
        return ResponseEntity.ok(Map.of("riskLevel", risk));
    }
}

