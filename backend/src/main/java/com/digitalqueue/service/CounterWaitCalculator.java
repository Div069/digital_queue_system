package com.digitalqueue.service;

import com.digitalqueue.persistence.entity.TokenEntity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Per-counter waiting line: order minutes are per customer; total wait is dynamic. */
public final class CounterWaitCalculator {

    private CounterWaitCalculator() {}

    public static Map<UUID, List<TokenEntity>> groupByAssignedCounter(List<TokenEntity> waiting) {
        Map<UUID, List<TokenEntity>> byCounter = new LinkedHashMap<>();
        for (TokenEntity t : waiting) {
            UUID counterId = t.getAssignedCounterId();
            if (counterId == null) {
                continue;
            }
            byCounter.computeIfAbsent(counterId, k -> new ArrayList<>()).add(t);
        }
        return byCounter;
    }

    public static int indexOnCounter(List<TokenEntity> counterQueue, UUID tokenId) {
        for (int i = 0; i < counterQueue.size(); i++) {
            if (counterQueue.get(i).getId().equals(tokenId)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Seconds until this customer's turn (sum of order times ahead on the same counter, using live
     * countdown for the head). Returns null until the head of the counter line has a running timer.
     */
    public static Integer waitRemainingSeconds(List<TokenEntity> counterQueue, int index) {
        if (counterQueue == null || counterQueue.isEmpty() || index < 0 || index >= counterQueue.size()) {
            return null;
        }
        TokenEntity head = counterQueue.get(0);
        if (head.getWaitEstimateSeconds() == null || head.getWaitFinalizedAt() == null) {
            return null;
        }
        Integer headRemaining =
                TimerMath.remainingSeconds(head.getWaitEstimateSeconds(), head.getWaitFinalizedAt());
        if (headRemaining == null) {
            return null;
        }
        if (index == 0) {
            return headRemaining;
        }
        int total = headRemaining;
        for (int j = 1; j <= index; j++) {
            Integer orderSeconds = counterQueue.get(j).getWaitEstimateSeconds();
            if (orderSeconds == null) {
                return null;
            }
            total += orderSeconds;
        }
        return total;
    }
}