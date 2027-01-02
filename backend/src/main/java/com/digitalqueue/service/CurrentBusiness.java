package com.digitalqueue.service;

import com.digitalqueue.config.AccountPrincipal;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.TokenEntity;
import com.digitalqueue.persistence.repo.QueueRepository;
import com.digitalqueue.persistence.repo.TokenRepository;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The signed-in person's business. Every staff and owner endpoint that takes an id checks it here, so
 * one business can't reach another's. Ids from elsewhere look the same as ids that don't exist.
 */
@Component
@Profile("local")
public class CurrentBusiness {

    private final QueueRepository queueRepository;
    private final TokenRepository tokenRepository;

    public CurrentBusiness(QueueRepository queueRepository, TokenRepository tokenRepository) {
        this.queueRepository = queueRepository;
        this.tokenRepository = tokenRepository;
    }

    public AccountPrincipal account() {
        return (AccountPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    public UUID id() {
        return account().businessId();
    }

    /** Also safe on public endpoints, where nobody may be signed in. */
    public boolean is(UUID businessId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null
                && auth.getPrincipal() instanceof AccountPrincipal account
                && account.businessId().equals(businessId);
    }

    public void requireQueue(UUID queueId) {
        queueRepository
                .findById(queueId)
                .filter(q -> q.getBusinessId().equals(id()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
    }

    public void requireToken(UUID tokenId) {
        requireQueue(tokenRepository
                .findById(tokenId)
                .map(TokenEntity::getQueueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TOKEN_NOT_FOUND", "Ticket not found")));
    }
}
