package com.emantahir.finance_tracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.emantahir.finance_tracker.model.Achievement;
import com.emantahir.finance_tracker.model.Progress;
import com.emantahir.finance_tracker.model.Transaction;

class GamificationServiceTest {

    private final GamificationService service = new GamificationService();

    @Test
    void incomeIsWorthMoreThanExpense() {
        List<Transaction> txs = List.of(
            new Transaction(50, "pay", LocalDate.now()),
            new Transaction(-20, "food", LocalDate.now())
        );
        assertEquals(15, service.calculatePoints(txs));
    }

    @Test
    void progressPercentWithinLevel() {
        Progress p = service.progressFromPoints(135);
        assertEquals(1, p.getLevel());
        assertEquals(35, p.getCurrentPoints());
        assertEquals(65, p.getPointsToNextLevel());
        assertEquals(35, p.getProgressPercent());
    }

    @Test
    void noTransactionsUnlocksNothing() {
        List<Achievement> achievements = service.evaluateAchievements(List.of());
        assertFalse(achievements.stream().anyMatch(Achievement::getUnlocked));
    }

    @Test
    void streakNeedsThreeDifferentDays() {
        LocalDate day = LocalDate.of(2026, 11, 1);
        List<Transaction> sameDay = List.of(
            new Transaction(-5, "food", day),
            new Transaction(-5, "food", day),
            new Transaction(-5, "food", day)
        );
        List<Transaction> threeDays = List.of(
            new Transaction(-5, "food", day),
            new Transaction(-5, "food", day.plusDays(1)),
            new Transaction(-5, "food", day.plusDays(2))
        );
        assertFalse(unlocked(service.evaluateAchievements(sameDay), "Getting Consistent"));
        assertTrue(unlocked(service.evaluateAchievements(threeDays), "Getting Consistent"));
    }

    private boolean unlocked(List<Achievement> achievements, String name) {
        return achievements.stream()
            .filter(a -> a.getName().equals(name))
            .findFirst()
            .map(Achievement::getUnlocked)
            .orElse(false);
    }
}
