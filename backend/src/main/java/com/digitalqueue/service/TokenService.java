package com.digitalqueue.service;

import com.digitalqueue.api.dto.CallNextResponse;
import com.digitalqueue.api.dto.ChosenItem;
import com.digitalqueue.api.dto.ClaimQrResponse;
import com.digitalqueue.api.dto.EnrollRequest;
import com.digitalqueue.api.dto.EnrollResponse;
import com.digitalqueue.api.dto.PublicBoardResponse;
import com.digitalqueue.api.dto.QueueBoardResponse;
import com.digitalqueue.api.dto.TokenViewResponse;
import com.digitalqueue.config.DigitalQueueProperties;
import com.digitalqueue.domain.BusinessStatus;
import com.digitalqueue.domain.QueueStatus;
import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.domain.VisitTiming;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.BusinessEntity;
import com.digitalqueue.persistence.entity.ChoiceEntity;
import com.digitalqueue.persistence.entity.ClaimEntity;
import com.digitalqueue.persistence.entity.CounterEntity;
import com.digitalqueue.persistence.entity.QuestionEntity;
import com.digitalqueue.persistence.entity.QueueEntity;
import com.digitalqueue.persistence.entity.TokenChoiceEntity;
import com.digitalqueue.persistence.entity.TokenEntity;
import com.digitalqueue.persistence.repo.BusinessRepository;
import com.digitalqueue.persistence.repo.ChoiceRepository;
import com.digitalqueue.persistence.repo.ClaimRepository;
import com.digitalqueue.persistence.repo.CounterChoiceJdbc;
import com.digitalqueue.persistence.repo.CounterRepository;
import com.digitalqueue.persistence.repo.QuestionRepository;
import com.digitalqueue.persistence.repo.QueueRepository;
import com.digitalqueue.persistence.repo.TokenChoiceRepository;
import com.digitalqueue.persistence.repo.TokenRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
    private final BusinessRepository businessRepository;
    private final QuestionRepository questionRepository;
    private final ChoiceRepository choiceRepository;
    private final TokenChoiceRepository tokenChoiceRepository;
    private final CounterChoiceJdbc counterChoices;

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
            WebPushService webPushService,
            BusinessRepository businessRepository,
            QuestionRepository questionRepository,
            ChoiceRepository choiceRepository,
            TokenChoiceRepository tokenChoiceRepository,
            CounterChoiceJdbc counterChoices) {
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
        this.businessRepository = businessRepository;
        this.questionRepository = questionRepository;
        this.choiceRepository = choiceRepository;
        this.tokenChoiceRepository = tokenChoiceRepository;
        this.counterChoices = counterChoices;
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
    public EnrollResponse enroll(UUID queueId, EnrollRequest request) {
        log.info("Enroll started queueId={}", queueId);
        try {
            return enrollInternal(queueId, request);
        } catch (ApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("Enroll failed queueId={}", queueId, ex);
            throw ex;
        }
    }

    private EnrollResponse enrollInternal(UUID queueId, EnrollRequest request) {
        QueueEntity queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
        if (queue.getStatus() != QueueStatus.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "QUEUE_CLOSED", "Not taking new tickets right now.");
        }
        BusinessEntity business = businessOf(queue);
        if (business.getStatus() != BusinessStatus.LIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "BUSINESS_NOT_LIVE", "This business isn't open yet.");
        }
        List<QuestionEntity> questions =
                questionRepository.findByBusinessIdAndArchivedFalseOrderByPositionAsc(business.getId());
        List<ChoiceEntity> choices = choiceRepository.findByQuestionIdInAndArchivedFalseOrderByPositionAsc(
                questions.stream().map(QuestionEntity::getId).toList());
        List<ChoiceRules.Line> lines = ChoiceRules.resolve(
                questions, choices, request.choices() == null ? List.of() : request.choices());
        String note = request.serviceNote() == null ? "" : request.serviceNote().trim();
        if (lines.isEmpty() && note.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NEED_REQUIRED", "Say what you need.");
        }
        String phoneHash = cryptoService.hashPhone(request.phone());
        var active = tokenRepository.findByQueueIdAndPhoneHashAndStatusIn(
                queueId, phoneHash, List.of(TokenStatus.WAITING, TokenStatus.CALLED));
        if (active.isPresent()) {
            // Knowing someone's number must not be enough to see or take over their ticket.
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "ALREADY_IN_LINE",
                    "This number already has a ticket here. Open it on the phone you joined with, or ask staff for help.");
        }

        LocalDate serviceDate = LocalDate.now(ZoneId.of(business.getTimezone()));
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
        token.setDisplayName(request.displayName().trim());
        token.setServiceNote(note.isEmpty() ? null : note);
        token.setWaitEstimateSeconds(ChoiceRules.estimateSeconds(business.getTiming(), lines));
        token.setStatus(TokenStatus.WAITING);
        token.setSortScore(sortScore);
        token.setCustomerAccessSecretHash(cryptoService.hashAccessSecret(accessSecret));
        token.setJoinedAt(now);
        token.setNoShowCount(0);
        tokenRepository.saveAndFlush(token);
        saveChoices(token.getId(), lines);
        Map<UUID, Set<UUID>> ticked = counterChoices.findByQueueId(queueId);
        counterManagementService.assignCounterForNewToken(queueId, token.getId(), counterId -> lines.stream()
                .allMatch(l -> ChoiceRules.handles(ticked.getOrDefault(counterId, Set.of()), l.choice(), choices)));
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

    @Transactional
    public TokenViewResponse getToken(UUID tokenId, String accessSecret) {
        TokenEntity token = loadForCustomer(tokenId, accessSecret);
        Long ahead = token.getStatus() == TokenStatus.WAITING ? peopleAheadFor(token) : null;
        BusinessEntity business = businessOf(queueRepository.findById(token.getQueueId()).orElseThrow());
        String assignedLabel = counterLabel(token.getAssignedCounterId());
        Integer waitRemaining = waitRemainingForCustomer(token, business.getTiming());
        ClaimQrResponse claim = claimRepository
                .findByTokenIdAndActiveTrue(token.getId())
                .map(this::claimForCustomerView)
                .orElse(null);
        String hint = business.getTiming() == VisitTiming.PREPARE_FIRST
                ? buildCustomerHint(token, ahead, waitRemaining, assignedLabel)
                : null;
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
                hint,
                business.getSlug(),
                business.getName(),
                chosenItems(List.of(token.getId())).getOrDefault(token.getId(), List.of()));
    }

    @Transactional
    public int clearActiveQueue(UUID queueId) {
        queueRepository
                .findById(queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
        List<TokenEntity> tokens = tokenRepository.findByQueueIdAndStatusInOrderBySortScoreAsc(queueId, TokenStatus.ACTIVE);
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
        if (queue.getStatus() == QueueStatus.CLOSED) {
            throw new ApiException(HttpStatus.CONFLICT, "QUEUE_CLOSED", "Queue is not open for calling");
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
        if (queue == null
                || queue.getStatus() == QueueStatus.CLOSED
                || businessOf(queue).getTiming() != VisitTiming.PREPARE_FIRST) {
            return;
        }
        List<CounterEntity> counters = counterRepository.findByQueueIdAndActiveTrueOrderByPositionAscIdAsc(queueId);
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
    public void arriveByCode(UUID businessId, String rawCode) {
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
        if (!queueRepository.findById(token.getQueueId()).orElseThrow().getBusinessId().equals(businessId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CODE_INVALID", "Invalid or expired code");
        }
        arrive(token);
    }

    /** Staff vouch for a called customer who can't show their code. */
    @Transactional
    public void arrive(UUID tokenId) {
        arrive(loadStaffMutable(tokenId));
    }

    /** The customer is at the counter. That ends the visit, unless the service only starts now. */
    private void arrive(TokenEntity token) {
        requireStatus(token, TokenStatus.CALLED, "Customer is not at counter");
        token.setVerifiedAt(Instant.now());
        revokeClaim(token);
        if (businessOf(queueRepository.findById(token.getQueueId()).orElseThrow()).getTiming()
                == VisitTiming.TIMED_SERVICE) {
            token.setStatus(TokenStatus.IN_SERVICE);
            outboxService.append("token", token.getId(), "TokenServiceStarted", Map.of(
                    "queueId", token.getQueueId().toString(), "tokenId", token.getId().toString()));
            afterQueueMutation(token.getQueueId());
        } else {
            serve(token);
        }
    }

    @Transactional
    public void finish(UUID tokenId) {
        TokenEntity token = loadStaffMutable(tokenId);
        requireStatus(token, TokenStatus.IN_SERVICE, "This service hasn't started");
        serve(token);
    }

    @Transactional
    public void noShow(UUID tokenId) {
        TokenEntity token = loadStaffMutable(tokenId);
        requireStatus(token, TokenStatus.CALLED, "Only called customers can be marked as not here");
        token.setStatus(TokenStatus.NO_SHOW);
        token.setNoShowCount(token.getNoShowCount() + 1);
        revokeClaim(token);
        outboxService.append("token", token.getId(), "TokenNoShow", Map.of(
                "queueId", token.getQueueId().toString(), "tokenId", token.getId().toString()));
        afterQueueMutation(token.getQueueId());
    }

    private void serve(TokenEntity token) {
        token.setStatus(TokenStatus.SERVED);
        token.setServedAt(Instant.now());
        outboxService.append("token", token.getId(), "TokenServed", Map.of(
                "queueId", token.getQueueId().toString(), "tokenId", token.getId().toString()));
        afterQueueMutation(token.getQueueId());
    }

    private void revokeClaim(TokenEntity token) {
        claimRepository.findByTokenIdAndActiveTrue(token.getId()).ifPresent(claim -> {
            claim.setActive(false);
            claim.setRevokedAt(Instant.now());
        });
    }

    private static void requireStatus(TokenEntity token, TokenStatus status, String message) {
        if (token.getStatus() != status) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE", message);
        }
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
        // Restarts the countdown if this customer is at the front; see startFrontTimers.
        token.setWaitFinalizedAt(null);
        afterQueueMutation(token.getQueueId());
    }

    @Transactional(readOnly = true)
    public QueueBoardResponse getBoard(UUID queueId) {
        QueueEntity queue = queueRepository.findById(queueId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEUE_NOT_FOUND", "Queue not found"));
        List<TokenEntity> waitingEntities =
                tokenRepository.findByQueueIdAndStatusOrderBySortScoreAsc(queueId, TokenStatus.WAITING);
        var byCounter = CounterWaitCalculator.groupByAssignedCounter(waitingEntities);
        List<TokenEntity> atCounter = tokenRepository.findByQueueIdAndStatusInOrderBySortScoreAsc(
                queueId, List.of(TokenStatus.CALLED, TokenStatus.IN_SERVICE));
        VisitTiming timing = businessOf(queue).getTiming();
        var chosen = chosenItems(Stream.concat(waitingEntities.stream(), atCounter.stream())
                .map(TokenEntity::getId)
                .toList());
        List<QueueBoardResponse.BoardToken> waiting = waitingEntities.stream()
                .map(t -> toBoardWaiting(
                        t,
                        waitSeconds(
                                timing,
                                t,
                                byCounter.getOrDefault(t.getAssignedCounterId(), List.of()),
                                atCounter.stream()
                                        .filter(c -> Objects.equals(c.getCounterId(), t.getAssignedCounterId()))
                                        .toList()),
                        chosen.getOrDefault(t.getId(), List.of())))
                .toList();
        List<QueueBoardResponse.BoardToken> called = new ArrayList<>();
        List<QueueBoardResponse.BoardToken> inService = new ArrayList<>();
        for (TokenEntity t : atCounter) {
            (t.getStatus() == TokenStatus.IN_SERVICE ? inService : called)
                    .add(toBoardAtCounter(t, chosen.getOrDefault(t.getId(), List.of())));
        }
        var counters = counterRepository.findByQueueIdAndActiveTrueOrderByPositionAscIdAsc(queueId).stream()
                .map(c -> new QueueBoardResponse.CounterOption(c.getId(), c.getLabel()))
                .toList();
        return new QueueBoardResponse(
                queueId,
                queue.getStatus(),
                projectionService.getVersion(queueId),
                queue.getDefaultWaitMinutes(),
                counters,
                waiting,
                called,
                inService,
                timing);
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

    private Integer waitRemainingForCustomer(TokenEntity token, VisitTiming timing) {
        if (token.getStatus() != TokenStatus.WAITING) {
            return null;
        }
        List<TokenEntity> atCounter = token.getAssignedCounterId() == null
                ? List.of()
                : tokenRepository.findByQueueIdAndStatusInAndCounterIdOrderBySortScoreAsc(
                        token.getQueueId(),
                        List.of(TokenStatus.CALLED, TokenStatus.IN_SERVICE),
                        token.getAssignedCounterId());
        return waitSeconds(timing, token, counterQueueFor(token), atCounter);
    }

    private static Integer waitSeconds(
            VisitTiming timing, TokenEntity token, List<TokenEntity> counterQueue, List<TokenEntity> atCounter) {
        int index = CounterWaitCalculator.indexOnCounter(counterQueue, token.getId());
        return switch (timing) {
            case PREPARE_FIRST -> CounterWaitCalculator.waitRemainingSeconds(counterQueue, index);
            case TIMED_SERVICE -> CounterWaitCalculator.serviceWaitSeconds(atCounter, counterQueue, index);
            case CALL_ONLY -> null;
        };
    }

    /** Where the order is made first, the clock starts when a customer reaches the front of a line. */
    private void startFrontTimers(UUID queueId) {
        QueueEntity queue = queueRepository.findById(queueId).orElseThrow();
        if (businessOf(queue).getTiming() != VisitTiming.PREPARE_FIRST) {
            return;
        }
        CounterWaitCalculator.groupByAssignedCounter(
                        tokenRepository.findByQueueIdAndStatusOrderBySortScoreAsc(queueId, TokenStatus.WAITING))
                .values()
                .forEach(line -> {
                    TokenEntity front = line.getFirst();
                    if (front.getWaitEstimateSeconds() != null && front.getWaitFinalizedAt() == null) {
                        front.setWaitFinalizedAt(Instant.now());
                    }
                });
    }

    private BusinessEntity businessOf(QueueEntity queue) {
        return businessRepository.findById(queue.getBusinessId()).orElseThrow();
    }

    private void saveChoices(UUID tokenId, List<ChoiceRules.Line> lines) {
        List<TokenChoiceEntity> rows = new ArrayList<>();
        for (ChoiceRules.Line line : lines) {
            TokenChoiceEntity row = new TokenChoiceEntity();
            row.setId(UUID.randomUUID());
            row.setTokenId(tokenId);
            row.setChoiceId(line.choice().getId());
            row.setName(line.choice().getName());
            row.setPriceMinor(line.choice().getPriceMinor());
            row.setQuantity(line.quantity());
            row.setPosition(rows.size());
            rows.add(row);
        }
        tokenChoiceRepository.saveAll(rows);
    }

    private Map<UUID, List<ChosenItem>> chosenItems(List<UUID> tokenIds) {
        return tokenChoiceRepository.findByTokenIdInOrderByPositionAsc(tokenIds).stream()
                .collect(Collectors.groupingBy(
                        TokenChoiceEntity::getTokenId,
                        Collectors.mapping(
                                c -> new ChosenItem(c.getName(), c.getQuantity(), c.getPriceMinor()),
                                Collectors.toList())));
    }

    private List<TokenEntity> counterQueueFor(TokenEntity token) {
        if (token.getAssignedCounterId() == null) {
            return List.of();
        }
        return tokenRepository
                .findByQueueIdAndStatusAndAssignedCounterIdOrderBySortScoreAsc(
                        token.getQueueId(), TokenStatus.WAITING, token.getAssignedCounterId());
    }

    private QueueBoardResponse.BoardToken toBoardWaiting(
            TokenEntity t, Integer remaining, List<ChosenItem> choices) {
        Integer orderMin =
                t.getWaitEstimateSeconds() != null ? t.getWaitEstimateSeconds() / 60 : null;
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
                counterLabel(t.getAssignedCounterId()),
                choices);
    }

    private QueueBoardResponse.BoardToken toBoardAtCounter(TokenEntity t, List<ChosenItem> choices) {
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
                t.getStatus() == TokenStatus.IN_SERVICE
                        ? CounterWaitCalculator.serviceRemainingSeconds(t)
                        : null,
                counterLabel(t.getCounterId()),
                choices);
    }

    private void afterQueueMutation(UUID queueId) {
        startFrontTimers(queueId);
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