package com.digitalqueue.service;

import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.CounterEntity;
import com.digitalqueue.persistence.entity.TokenEntity;
import com.digitalqueue.persistence.repo.CounterRepository;
import com.digitalqueue.persistence.repo.QueueRepository;
import com.digitalqueue.persistence.repo.TokenRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.context.annotation.Profile("local")
public class CounterManagementService {

    private final CounterRepository counterRepository;
    private final TokenRepository tokenRepository;
    private final QueueRepository queueRepository;

    public CounterManagementService(
            CounterRepository counterRepository,
            TokenRepository tokenRepository,
            QueueRepository queueRepository) {
        this.counterRepository = counterRepository;
        this.tokenRepository = tokenRepository;
        this.queueRepository = queueRepository;
    }

    @Transactional(readOnly = true)
    public int activeCounterCount(UUID queueId) {
        return (int) counterRepository.countByQueueIdAndActiveTrue(queueId);
    }

    @Transactional
    public int setActiveCounterCount(UUID queueId, int desiredCount) {
        if (desiredCount < 1 || desiredCount > 12) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_COUNT", "Counter count must be 1–12");
        }
        long pipeline = tokenRepository.countByQueueIdAndStatusIn(
                queueId, TokenStatus.ACTIVE);
        if (pipeline > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "PIPELINE_NOT_EMPTY",
                    "Finish or clear all waiting/called customers before changing counter count");
        }
        List<CounterEntity> existing = counterRepository.findByQueueIdAndActiveTrueOrderByPositionAscIdAsc(queueId);
        int active = existing.size();
        if (desiredCount > active) {
            for (int n = active + 1; n <= desiredCount; n++) {
                CounterEntity c = new CounterEntity();
                c.setId(UUID.randomUUID());
                c.setQueueId(queueId);
                c.setLabel("Counter " + n);
                c.setActive(true);
                c.setPosition(n);
                counterRepository.save(c);
            }
        } else if (desiredCount < active) {
            List<CounterEntity> toDeactivate = new ArrayList<>(existing.subList(desiredCount, active));
            for (CounterEntity c : toDeactivate) {
                c.setActive(false);
            }
        }
        return (int) counterRepository.countByQueueIdAndActiveTrue(queueId);
    }

    /**
     * Initial assignment only — never moves customers already allocated to a counter.
     * Picks the counter with the fewest people on its line that can handle what they chose; ties rotate.
     */
    @Transactional
    public void assignCounterForNewToken(UUID queueId, UUID tokenId, Predicate<UUID> canHandle) {
        queueRepository.findByIdForUpdate(queueId);
        TokenEntity token = tokenRepository.findById(tokenId).orElse(null);
        if (token == null || token.getStatus() != TokenStatus.WAITING || token.getAssignedCounterId() != null) {
            return;
        }
        List<CounterEntity> counters = counterRepository.findByQueueIdAndActiveTrueOrderByPositionAscIdAsc(queueId).stream()
                .filter(c -> canHandle.test(c.getId()))
                .toList();
        if (counters.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "NO_COUNTER",
                    "No single counter here handles all of that. Choose fewer things now, and join again for the"
                            + " rest after you've been seen.");
        }
        long minLoad = Long.MAX_VALUE;
        List<CounterEntity> tied = new ArrayList<>();
        for (CounterEntity counter : counters) {
            long load = tokenRepository.countByQueueIdAndStatusInAndAssignedCounterId(
                    queueId, TokenStatus.ACTIVE, counter.getId());
            if (load < minLoad) {
                minLoad = load;
                tied.clear();
                tied.add(counter);
            } else if (load == minLoad) {
                tied.add(counter);
            }
        }
        CounterEntity pick = tied.getFirst();
        if (tied.size() > 1) {
            long assignedWaiting =
                    tokenRepository.countByQueueIdAndStatusAndAssignedCounterIdNotNull(queueId, TokenStatus.WAITING);
            pick = tied.get((int) (assignedWaiting % tied.size()));
        }
        token.setAssignedCounterId(pick.getId());
    }

    @Transactional
    public void setAssignedCounterManually(UUID tokenId, UUID counterId) {
        TokenEntity token = tokenRepository
                .findById(tokenId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TOKEN_NOT_FOUND", "Token not found"));
        if (token.getStatus() != TokenStatus.WAITING) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Only WAITING customers can change counter");
        }
        CounterEntity counter = counterRepository
                .findByIdAndQueueIdAndActiveTrue(counterId, token.getQueueId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "COUNTER_INVALID", "Counter not found"));
        token.setAssignedCounterId(counter.getId());
    }
}