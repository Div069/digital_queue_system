package com.digitalqueue.service;

import com.digitalqueue.api.dto.CallNextResponse;
import com.digitalqueue.api.dto.ClaimQrResponse;
import com.digitalqueue.api.dto.EnrollResponse;
import com.digitalqueue.api.dto.PublicBoardResponse;
import com.digitalqueue.api.dto.QueueBoardResponse;
import com.digitalqueue.api.dto.TokenViewResponse;
import com.digitalqueue.config.DigitalQueueProperties;
import com.digitalqueue.domain.QueueStatus;
import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.persistence.entity.CounterEntity;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.ClaimEntity;
import com.digitalqueue.persistence.entity.QueueEntity;
import com.digitalqueue.persistence.entity.TokenEntity;
import com.digitalqueue.persistence.repo.ClaimRepository;
import com.digitalqueue.persistence.repo.CounterRepository;
import com.digitalqueue.persistence.repo.QueueRepository;
import com.digitalqueue.persistence.repo.TokenRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.context.annotation.Profile("local")
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    private final QueueRepository queueRepository;
    private final TokenRepository tokenRepository;
    private final CounterRepository counterRepository;
    private final ClaimRepository claimRepository;
    private final CryptoService cryptoService;
    private final OutboxService outboxService;
    private final CallNextJdbc callNextJdbc;
    private final QueueProjectionService projectionService;
    private final QueueEventNotifier eventNotifier;
    private final DigitalQueueProperties properties;
    private final DailySeqAllocator dailySeqAllocator;
    private final CounterManagementService counterManagementService;
    private final WebPushService webPushService;

    public TokenService(
            QueueRepository queueRepository,
            TokenRepository tokenRepository,
            CounterRepository counterRepository,
            ClaimRepository claimRepository,
            CryptoService cryptoService,
            OutboxService outboxService,
            CallNextJdbc callNextJdbc,
            QueueProjectionService projectionService,
            QueueEventNotifier eventNotifier,
            DigitalQueueProperties properties,
            DailySeqAllocator dailySeqAllocator,
            CounterManagementService counterManagementService,
            WebPushService webPushService) {
        this.queueRepository = queueRepository;
        this.tokenRepository = tokenRepository;
        this.counterRepository = counterRepository;
        this.claimRepository = claimRepository;
        this.cryptoService = cryptoService;
        this.outboxService = outboxService;
        this.callNextJdbc = callNextJdbc;
        this.projectionService = projectionService;
        this.eventNotifier = eventNotifier;
        this.properties = properties;
        this.dailySeqAllocator = dailySeqAllocator;
        this.counterManagementService = counterManagementService;
        this.webPushService = webPushService;
    }

    public String pushPublicKey() {
        return webPushService.publicKey();
    }

    @Transactional
    public void subscribePush(UUID tokenId, String accessSecret, String endpoint, String p256dh, String auth) {
        TokenEntity token = loadForCustomer(tokenId, accessSecret);
        webPushService.saveSubscription(token.getId(), endpoint, p256dh, auth);
    }

    @Transactional
    public EnrollResponse enroll(UUID queueId, String displayName, String phone, String serviceNote) {
        log.info("Enroll started queueId={}", queueId);
        try {
            return enrollInternal(queueId, displayName, phone, serviceNote);
        } catch (RuntimeException ex) {
            log.error("Enroll failed queueId={}", queueId, ex);
            throw ex;
        }
    }

    private EnrollResponse enrollInternal(UUID queueId, String displayName, String phone, String serviceNote) {
        QueueEntity queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
        if (queue.getStatus() != QueueStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "QUEUE_CLOSED", "Queue is not accepting joins");
        }
        String phoneHash = cryptoService.hashPhone(phone);
        var active = tokenRepository.findByQueueIdAndPhoneHashAndStatusIn(
                queueId, phoneHash, List.of(TokenStatus.WAITING, TokenStatus.CALLED));
        if (active.isPresent()) {
            return resumeActiveToken(active.get(), displayName, serviceNote);
        }

        LocalDate serviceDate = LocalDate.now(ZoneOffset.UTC);
        int nextSeq = dailySeqAllocator.nextDailySeq(queueId, serviceDate);
        String displayNumber = queue.getPrefix() + "-" + nextSeq;
        String accessSecret = cryptoService.newAccessSecretPlaintext();
        Instant now = Instant.now();
        long sortScore = now.toEpochMilli();

        TokenEntity token = new TokenEntity();
        token.setId(UUID.randomUUID());
        token.setQueueId(queueId);
        token.setServiceDate(serviceDate);
        token.setDailySeq(nextSeq);
        token.setDisplayNumber(displayNumber);
        token.setPhoneHash(phoneHash);
        token.setDisplayName(displayName);
        token.setServiceNote(serviceNote != null ? serviceNote.trim() : null);
        token.setStatus(TokenStatus.WAITING);
        token.setSortScore(sortScore);
        token.setCustomerAccessSecretHash(cryptoService.hashAccessSecret(accessSecret));
        token.setJoinedAt(now);
        token.setNoShowCount(0);
        tokenRepository.saveAndFlush(token);
        counterManagementService.assignCounterForNewToken(queueId, token.getId());
        TokenEntity enrolled = tokenRepository.findById(token.getId()).orElseThrow();

        outboxService.append("token", token.getId(), "TokenEnrolled", Map.of(
                "queueId", queueId.toString(),
                "tokenId", token.getId().toString(),
                "status", TokenStatus.WAITING.name()));
        afterQueueMutation(queueId);

        long ahead = peopleAheadFor(enrolled);
        log.info(
                "Enroll ok queueId={} tokenId={} displayNumber={}",
                queueId,
                enrolled.getId(),
                displayNumber);
        return new EnrollResponse(enrolled.getId(), displayNumber, accessSecret, ahead, TokenStatus.WAITING);
    }

    /** Same phone + queue while still WAITING/CALLED → open existing token (new access secret for this browser). */
    private EnrollResponse resumeActiveToken(TokenEntity token, String displayName, String serviceNote) {
        if (displayName != null && !displayName.isBlank()) {
            token.setDisplayName(displayName.trim());
        }
        if (serviceNote != null && !serviceNote.isBlank()) {
            token.setServiceNote(serviceNote.trim());
        }
        String accessSecret = cryptoService.newAccessSecretPlaintext();
        token.setCustomerAccessSecretHash(cryptoService.hashAccessSecret(accessSecret));
        long ahead = token.getStatus() == TokenStatus.WAITING ? peopleAheadFor(token) : 0;
        return new EnrollResponse(
                token.getId(),
                token.getDisplayNumber(),
                accessSecret,
                ahead,
                token.getStatus());
    }

    @Transactional
    public TokenViewResponse getToken(UUID tokenId, String accessSecret) {
        TokenEntity token = loadForCustomer(tokenId, accessSecret);
        Long ahead = token.getStatus() == TokenStatus.WAITING ? peopleAheadFor(token) : null;
        String assignedLabel = counterLabel(token.getAssignedCounterId());
        Integer waitRemaining = waitRemainingForCustomer(token);
        ClaimQrResponse claim = claimRepository
                .findByTokenIdAndActiveTrue(token.getId())
                .map(this::claimForCustomerView)
                .orElse(null);
        String hint = buildCustomerHint(token, ahead, waitRemaining, assignedLabel);
        return new TokenViewResponse(
                token.getId(),
                token.getQueueId(),
                token.getDisplayNumber(),
                token.getServiceNote(),
                token.getStatus(),
                ahead,
                token.getCounterId(),
                assignedLabel,
                token.getCalledAt(),
                claim,
                waitRemaining,
                hint);
    }

    @Transactional
    public int clearActiveQueue(UUID queueId) {
        queueRepository
                .findById(queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
        List<TokenStatus> pipeline = List.of(TokenStatus.WAITING, TokenStatus.CALLED);
        List<TokenEntity> tokens = tokenRepository.findByQueueIdAndStatusInOrderBySortScoreAsc(queueId, pipeline);
        Instant now = Instant.now();
        for (TokenEntity token : tokens) {
            claimRepository.findByTokenIdAndActiveTrue(token.getId()).ifPresent(claim -> {
                claim.setActive(false);
                claim.setRevokedAt(now);
            });
            token.setStatus(TokenStatus.CANCELLED);
            token.setWaitEstimateSeconds(null);
            token.setWaitFinalizedAt(null);
            token.setPrepEstimateSeconds(null);
            token.setPrepStartedAt(null);
            outboxService.append("token", token.getId(), "TokenCancelled", Map.of(
                    "queueId", queueId.toString(),
                    "tokenId", token.getId().toString(),
                    "reason", "STAFF_CLEAR_QUEUE"));
        }
        if (!tokens.isEmpty()) {
            queueRepository.findById(queueId).ifPresent(q -> q.setWaitPublishedAt(null));
            afterQueueMutation(queueId);
        }
        return tokens.size();
    }

    @Transactional
    public void cancel(UUID tokenId, String accessSecret) {
        TokenEntity token = loadForCustomer(tokenId, accessSecret);
        if (token.getStatus() != TokenStatus.WAITING) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Only WAITING tokens can be cancelled");
        }
        token.setStatus(TokenStatus.CANCELLED);
        outboxService.append("token", token.getId(), "TokenCancelled", Map.of(
                "queueId", token.getQueueId().toString(), "tokenId", token.getId().toString()));
        afterQueueMutation(token.getQueueId());
    }

    @Transactional
    public CallNextResponse callNext(UUID queueId, UUID counterId) {
        QueueEntity queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
        if (queue.getStatus() != QueueStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "QUEUE_PAUSED", "Queue is not open for calling");
        }
        counterRepository
                .findByIdAndQueueIdAndActiveTrue(counterId, queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "COUNTER_INVALID", "Counter not found"));

        UUID tokenId = callNextJdbc.callNext(queueId, counterId).orElseThrow(
                () -> new ApiException(HttpStatus.CONFLICT, "QUEUE_EMPTY", "No one waiting"));

        TokenEntity token = tokenRepository.findById(tokenId).orElseThrow();
        claimRepository.findByTokenIdAndActiveTrue(token.getId()).ifPresent(existing -> {
            existing.setActive(false);
            existing.setRevokedAt(Instant.now());
        });

        ClaimEntity claim = new ClaimEntity();
        claim.setId(UUID.randomUUID());
        claim.setTokenId(token.getId());
        claim.setCounterId(counterId);
        claim.setActive(true);
        claim.setExpiresAt(Instant.now().plusSeconds(properties.claim().graceMinutes() * 60L));
        claim.setHmacTag(cryptoService.signClaim(claim.getId()));
        String verificationCode = cryptoService.verificationCodeForClaim(claim.getId());
        claim.setVerificationCodeHash(cryptoService.hashVerificationCode(verificationCode));
        claimRepository.save(claim);

        outboxService.append("token", token.getId(), "TokenCalled", Map.of(
                "queueId", queueId.toString(),
                "tokenId", token.getId().toString(),
                "counterId", counterId.toString(),
                "claimId", claim.getId().toString()));
        afterQueueMutation(queueId);
        webPushService.notifyCalled(token, counterLabel(counterId));

        return new CallNextResponse(
                token.getId(),
                token.getDisplayNumber(),
                toClaimDto(claim, counterLabel(counterId), verificationCode));
    }

    @Transactional
    public void tryAutoCallWhenReady(UUID queueId) {
        QueueEntity queue = queueRepository.findById(queueId).orElse(null);
        if (queue == null || queue.getStatus() != QueueStatus.OPEN) {
            return;
        }
        List<CounterEntity> counters = counterRepository.findByQueueIdAndActiveTrueOrderByIdAsc(queueId);
        for (CounterEntity counter : counters) {
            if (tokenRepository.countByQueueIdAndStatusAndCounterId(
                            queueId, TokenStatus.CALLED, counter.getId())
                    > 0) {
                continue;
            }
            var waiting =
                    tokenRepository.findByQueueIdAndStatusOrderBySortScoreAsc(queueId, TokenStatus.WAITING);
            TokenEntity next = waiting.stream()
                    .filter(t -> counter.getId().equals(t.getAssignedCounterId()))
                    .findFirst()
                    .orElse(null);
            if (next == null) {
                continue;
            }
            if (next.getWaitFinalizedAt() == null || next.getWaitEstimateSeconds() == null) {
                continue;
            }
            Integer remaining =
                    TimerMath.remainingSeconds(next.getWaitEstimateSeconds(), next.getWaitFinalizedAt());
            if (remaining == null || remaining > 0) {
                continue;
            }
            callNext(queueId, counter.getId());
        }
    }

    @Transactional
    public void verifyAndServeByCode(String rawCode) {
        String hash = cryptoService.hashVerificationCode(rawCode);
        ClaimEntity claim = claimRepository
                .findByVerificationCodeHashAndActiveTrue(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CODE_INVALID", "Invalid or expired code"));
        if (claim.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.GONE, "CODE_EXPIRED", "Code has expired");
        }
        TokenEntity token = tokenRepository
                .findById(claim.getTokenId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TOKEN_NOT_FOUND", "Token not found"));
        if (token.getStatus() != TokenStatus.CALLED) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Customer is not at counter");
        }
        token.setVerifiedAt(Instant.now());
        token.setStatus(TokenStatus.SERVED);
        token.setServedAt(Instant.now());
        claim.setActive(false);
        claim.setRevokedAt(Instant.now());
        outboxService.append("token", token.getId(), "TokenServed", Map.of(
                "queueId", token.getQueueId().toString(), "tokenId", token.getId().toString()));
        afterQueueMutation(token.getQueueId());
    }

    @Transactional
    public void setAssignedCounter(UUID tokenId, UUID counterId) {
        counterManagementService.setAssignedCounterManually(tokenId, counterId);
        TokenEntity token = tokenRepository.findById(tokenId).orElseThrow();
        afterQueueMutation(token.getQueueId());
    }

    @Transactional
    public void publishWaitEstimate(UUID tokenId, int orderMinutes) {
        TokenEntity token = loadStaffMutable(tokenId);
        if (token.getStatus() != TokenStatus.WAITING) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", "Wait override only for WAITING tokens");
        }
        token.setWaitEstimateSeconds(orderMinutes * 60);
        List<TokenEntity> counterQueue = counterQueueFor(token);
        int idx = CounterWaitCalculator.indexOnCounter(counterQueue, tokenId);
        if (idx == 0) {
            token.setWaitFinalizedAt(Instant.now());
        } else if (idx > 0) {
            token.setWaitFinalizedAt(null);
        }
        afterQueueMutation(token.getQueueId());
    }

    @Transactional(readOnly = true)
    public QueueBoardResponse getBoard(UUID queueId) {
        QueueEntity queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
        List<TokenEntity> waitingEntities =
                tokenRepository.findByQueueIdAndStatusOrderBySortScoreAsc(queueId, TokenStatus.WAITING);
        var byCounter = CounterWaitCalculator.groupByAssignedCounter(waitingEntities);
        List<QueueBoardResponse.BoardToken> waiting = waitingEntities.stream()
                .map(t -> toBoardWaiting(t, byCounter.get(t.getAssignedCounterId())))
                .toList();
        List<QueueBoardResponse.BoardToken> called = tokenRepository
                .findByQueueIdAndStatusOrderBySortScoreAsc(queueId, TokenStatus.CALLED)
                .stream()
                .map(this::toBoardCalled)
                .toList();
        var counters = counterRepository.findByQueueIdAndActiveTrueOrderByIdAsc(queueId).stream()
                .map(c -> new QueueBoardResponse.CounterOption(c.getId(), c.getLabel()))
                .toList();
        return new QueueBoardResponse(
                queueId,
                queue.getStatus(),
                projectionService.getVersion(queueId),
                queue.getDefaultWaitMinutes(),
                counters,
                waiting,
                called);
    }

    private TokenEntity loadForCustomer(UUID tokenId, String accessSecret) {
        if (accessSecret == null || accessSecret.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ACCESS_SECRET_REQUIRED", "Missing access secret");
        }
        TokenEntity token = tokenRepository.findById(tokenId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TOKEN_NOT_FOUND", "Token not found"));
        if (!cryptoService.verifyAccessSecret(accessSecret, token.getCustomerAccessSecretHash())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Invalid access secret");
        }
        return token;
    }

    private ClaimQrResponse claimForCustomerView(ClaimEntity claim) {
        String code = cryptoService.verificationCodeForClaim(claim.getId());
        String expectedHash = cryptoService.hashVerificationCode(code);
        if (claim.getVerificationCodeHash() == null
                || !expectedHash.equals(claim.getVerificationCodeHash())) {
            claim.setVerificationCodeHash(expectedHash);
            claimRepository.save(claim);
        }
        return toClaimDto(claim, counterLabel(claim.getCounterId()), code);
    }

    private ClaimQrResponse toClaimDto(ClaimEntity claim, String counterLabel, String verificationCodePlain) {
        return new ClaimQrResponse(
                claim.getId(), claim.getHmacTag(), claim.getExpiresAt(), verificationCodePlain, counterLabel);
    }

    private long peopleAheadFor(TokenEntity token) {
        if (token.getAssignedCounterId() != null) {
            return tokenRepository.countAheadOnAssignedCounter(
                    token.getQueueId(), token.getAssignedCounterId(), token.getSortScore());
        }
        return tokenRepository.countAhead(token.getQueueId(), token.getSortScore());
    }

    private String counterLabel(UUID counterId) {
        if (counterId == null) {
            return null;
        }
        return counterRepository.findById(counterId).map(CounterEntity::getLabel).orElse(null);
    }

    private String buildCustomerHint(
            TokenEntity token, Long ahead, Integer waitRemaining, String assignedCounterLabel) {
        if (token.getStatus() != TokenStatus.WAITING || assignedCounterLabel == null) {
            return null;
        }
        if (waitRemaining == null) {
            if (ahead != null && ahead == 0) {
                return "You're next at "
                        + assignedCounterLabel
                        + " — your prep timer will start shortly once staff enter your order time.";
            }
            return "You're in line at "
                    + assignedCounterLabel
                    + " — your countdown will appear after staff set order times ahead of you.";
        }
        UUID counterId = token.getAssignedCounterId();
        if (counterId != null
                && tokenRepository.countByQueueIdAndStatusAndCounterId(
                                token.getQueueId(), TokenStatus.CALLED, counterId)
                        > 0
                && ahead != null
                && ahead >= 1
                && waitRemaining <= 0) {
            return "Please proceed toward "
                    + assignedCounterLabel
                    + " — your turn will be up shortly.";
        }
        if (ahead != null && ahead == 0 && waitRemaining <= 0) {
            return "Please proceed to " + assignedCounterLabel + " now.";
        }
        return null;
    }

    private TokenEntity loadStaffMutable(UUID tokenId) {
        return tokenRepository
                .findById(tokenId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TOKEN_NOT_FOUND", "Token not found"));
    }

    private Integer waitRemainingForCustomer(TokenEntity token) {
        if (token.getStatus() != TokenStatus.WAITING) {
            return null;
        }
        List<TokenEntity> counterQueue = counterQueueFor(token);
        int idx = CounterWaitCalculator.indexOnCounter(counterQueue, token.getId());
        return CounterWaitCalculator.waitRemainingSeconds(counterQueue, idx);
    }

    private List<TokenEntity> counterQueueFor(TokenEntity token) {
        if (token.getAssignedCounterId() == null) {
            return List.of();
        }
        return tokenRepository
                .findByQueueIdAndStatusAndAssignedCounterIdOrderBySortScoreAsc(
                        token.getQueueId(), TokenStatus.WAITING, token.getAssignedCounterId());
    }

    private QueueBoardResponse.BoardToken toBoardWaiting(TokenEntity t, List<TokenEntity> counterQueue) {
        List<TokenEntity> queue =
                counterQueue != null ? counterQueue : new ArrayList<>();
        int idx = CounterWaitCalculator.indexOnCounter(queue, t.getId());
        Integer orderMin =
                t.getWaitEstimateSeconds() != null ? t.getWaitEstimateSeconds() / 60 : null;
        Integer remaining = idx >= 0
                ? CounterWaitCalculator.waitRemainingSeconds(queue, idx)
                : null;
        return new QueueBoardResponse.BoardToken(
                t.getId(),
                t.getDisplayNumber(),
                t.getDisplayName(),
                t.getServiceNote(),
                t.getStatus(),
                t.getCounterId(),
                t.getAssignedCounterId(),
                false,
                orderMin,
                remaining,
                counterLabel(t.getAssignedCounterId()));
    }

    private QueueBoardResponse.BoardToken toBoardCalled(TokenEntity t) {
        return new QueueBoardResponse.BoardToken(
                t.getId(),
                t.getDisplayNumber(),
                t.getDisplayName(),
                t.getServiceNote(),
                t.getStatus(),
                t.getCounterId(),
                null,
                t.getVerifiedAt() != null,
                null,
                null,
                counterLabel(t.getCounterId()));
    }

    private void afterQueueMutation(UUID queueId) {
        try {
            projectionService.onQueueChanged(queueId);
        } catch (Exception ex) {
            log.warn("Redis projection skipped queueId={}: {}", queueId, ex.toString());
            log.debug("Redis projection failure queueId={}", queueId, ex);
        }
        try {
            eventNotifier.publishBoard(queueId, PublicBoardResponse.from(getBoard(queueId)));
        } catch (Exception ex) {
            log.warn("Live board notify failed queueId={}: {}", queueId, ex.toString());
            log.debug("SSE board failure queueId={}", queueId, ex);
        }
    }
}