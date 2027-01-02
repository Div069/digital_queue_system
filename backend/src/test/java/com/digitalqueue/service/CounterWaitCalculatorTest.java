package com.digitalqueue.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.persistence.entity.TokenEntity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class CounterWaitCalculatorTest {

    @Test
    void serviceWaitIsWhatIsLeftInTheChairPlusEveryoneAhead() {
        TokenEntity inChair = token(TokenStatus.IN_SERVICE, 1800);
        inChair.setVerifiedAt(Instant.now().minusSeconds(600));
        var line = List.of(token(TokenStatus.WAITING, 900), token(TokenStatus.WAITING, 2700));

        // Their own 45 minutes happens in the chair, so it isn't part of the wait.
        assertThat(CounterWaitCalculator.serviceWaitSeconds(List.of(inChair), line, 1)).isBetween(2098, 2101);
        assertThat(CounterWaitCalculator.serviceWaitSeconds(List.of(), line, 0)).isZero();
    }

    @Test
    void serviceWaitIsUnknownUntilEveryoneAheadHasATime() {
        var line = List.of(token(TokenStatus.WAITING, null), token(TokenStatus.WAITING, 900));

        assertThat(CounterWaitCalculator.serviceWaitSeconds(List.of(), line, 1)).isNull();
    }

    private static TokenEntity token(TokenStatus status, Integer seconds) {
        TokenEntity t = new TokenEntity();
        t.setStatus(status);
        t.setWaitEstimateSeconds(seconds);
        return t;
    }
}
