package com.digitalqueue.service;

import java.time.Instant;

public final class TimerMath {

    private TimerMath() {}

    public static Integer remainingSeconds(Integer estimateSeconds, Instant startedAt) {
        if (estimateSeconds == null || startedAt == null) {
            return null;
        }
        long elapsed = Instant.now().getEpochSecond() - startedAt.getEpochSecond();
        return (int) Math.max(0, estimateSeconds - elapsed);
    }

    public static String formatMmSs(Integer totalSeconds) {
        if (totalSeconds == null) {
            return "—";
        }
        int m = totalSeconds / 60;
        int s = totalSeconds % 60;
        return "%d:%02d".formatted(m, s);
    }
}