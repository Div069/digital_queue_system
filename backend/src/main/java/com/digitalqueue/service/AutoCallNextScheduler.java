package com.digitalqueue.service;

import com.digitalqueue.persistence.repo.TokenRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class AutoCallNextScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutoCallNextScheduler.class);

    private final TokenRepository tokenRepository;
    private final TokenService tokenService;

    public AutoCallNextScheduler(TokenRepository tokenRepository, TokenService tokenService) {
        this.tokenRepository = tokenRepository;
        this.tokenService = tokenService;
    }

    @Scheduled(fixedDelay = 2000)
    public void tick() {
        for (UUID queueId : tokenRepository.findQueueIdsWithRunningTimers()) {
            try {
                tokenService.tryAutoCallWhenReady(queueId);
            } catch (RuntimeException ex) {
                // One business's problem must not hold up everyone else's calls.
                log.warn("Auto call failed queueId={}", queueId, ex);
            }
        }
    }
}
