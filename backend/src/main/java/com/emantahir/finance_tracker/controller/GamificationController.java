package com.emantahir.finance_tracker.controller;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.emantahir.finance_tracker.model.Achievement;
import com.emantahir.finance_tracker.model.Progress;
import com.emantahir.finance_tracker.model.Transaction;
import com.emantahir.finance_tracker.service.GamificationService;
import com.emantahir.finance_tracker.service.TransactionService;

@RestController
@RequestMapping("/gamification")
public class GamificationController {

    private final TransactionService transactionService;
    private final GamificationService service;

    public GamificationController(TransactionService transactionService, GamificationService service) {
        this.transactionService = transactionService;
        this.service = service;
    }

    @GetMapping("/points")
    public Map<String, Integer> getPoints() {
        List<Transaction> txs = transactionService.getAllTransactions();
        int points = service.calculatePoints(txs);
        return Map.of("points" , points);
    }

    @GetMapping("/achievements")
    public List<Achievement> getAchievements() {
        List<Transaction> txs = transactionService.getAllTransactions();
        return service.evaluateAchievements(txs);
    }

    @GetMapping("/progress")
    public Progress getProgress() {
        List<Transaction> txs = transactionService.getAllTransactions();
        int points = service.calculatePoints(txs);
        return service.progressFromPoints(points);
    }
}
