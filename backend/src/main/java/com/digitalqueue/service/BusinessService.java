package com.digitalqueue.service;

import com.digitalqueue.api.dto.AccountResponse;
import com.digitalqueue.api.dto.BusinessSetupResponse;
import com.digitalqueue.api.dto.BusinessUpdateRequest;
import com.digitalqueue.api.dto.CountersRequest;
import com.digitalqueue.api.dto.PublicBusinessResponse;
import com.digitalqueue.api.dto.QuestionView;
import com.digitalqueue.api.dto.QuestionsRequest;
import com.digitalqueue.api.dto.SignupRequest;
import com.digitalqueue.config.AccountPrincipal;
import com.digitalqueue.config.DigitalQueueProperties;
import com.digitalqueue.domain.BusinessStatus;
import com.digitalqueue.domain.BusinessType;
import com.digitalqueue.domain.QueueStatus;
import com.digitalqueue.domain.StaffRole;
import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.BusinessEntity;
import com.digitalqueue.persistence.entity.ChoiceEntity;
import com.digitalqueue.persistence.entity.CounterEntity;
import com.digitalqueue.persistence.entity.QuestionEntity;
import com.digitalqueue.persistence.entity.QueueEntity;
import com.digitalqueue.persistence.repo.BusinessRepository;
import com.digitalqueue.persistence.repo.ChoiceRepository;
import com.digitalqueue.persistence.repo.CounterChoiceJdbc;
import com.digitalqueue.persistence.repo.CounterRepository;
import com.digitalqueue.persistence.repo.QuestionRepository;
import com.digitalqueue.persistence.repo.QueueRepository;
import com.digitalqueue.persistence.repo.StaffUserRepository;
import com.digitalqueue.persistence.repo.TokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Signing up a business and everything its owner can change. */
@Service
@Profile("local")
public class BusinessService {

    private final BusinessRepository businessRepository;
    private final QueueRepository queueRepository;
    private final CounterRepository counterRepository;
    private final CounterChoiceJdbc counterChoices;
    private final QuestionRepository questionRepository;
    private final ChoiceRepository choiceRepository;
    private final StaffUserRepository staffUserRepository;
    private final TokenRepository tokenRepository;
    private final AccountService accountService;
    private final CurrentBusiness currentBusiness;
    private final DigitalQueueProperties properties;

    public BusinessService(
            BusinessRepository businessRepository,
            QueueRepository queueRepository,
            CounterRepository counterRepository,
            CounterChoiceJdbc counterChoices,
            QuestionRepository questionRepository,
            ChoiceRepository choiceRepository,
            StaffUserRepository staffUserRepository,
            TokenRepository tokenRepository,
            AccountService accountService,
            CurrentBusiness currentBusiness,
            DigitalQueueProperties properties) {
        this.businessRepository = businessRepository;
        this.queueRepository = queueRepository;
        this.counterRepository = counterRepository;
        this.counterChoices = counterChoices;
        this.questionRepository = questionRepository;
        this.choiceRepository = choiceRepository;
        this.staffUserRepository = staffUserRepository;
        this.tokenRepository = tokenRepository;
        this.accountService = accountService;
        this.currentBusiness = currentBusiness;
        this.properties = properties;
    }

    @Transactional
    public String signUp(SignupRequest request) {
        requireInvite(request.inviteCode());
        BusinessType type = request.type();

        BusinessEntity business = new BusinessEntity();
        business.setId(UUID.randomUUID());
        business.setName(request.businessName().trim());
        business.setSlug(freeSlug(request.businessName()));
        business.setType(type);
        business.setTiming(type.timing());
        business.setTimezone(validZone(request.timezone()));
        business.setStatus(BusinessStatus.DRAFT);
        businessRepository.saveAndFlush(business);
        accountService.create(business.getId(), request.username(), request.password(), StaffRole.OWNER);

        QueueEntity queue = new QueueEntity();
        queue.setId(UUID.randomUUID());
        queue.setBusinessId(business.getId());
        queue.setPrefix("A");
        queue.setStatus(QueueStatus.OPEN);
        queue.setCreatedAt(Instant.now());
        queueRepository.saveAndFlush(queue);

        saveCounters(queue.getId(), List.of(), type.counters().stream()
                .map(label -> new CountersRequest.Counter(null, label, Set.of()))
                .toList());
        if (type.question() != null) {
            var starter = type.question();
            saveQuestions(business.getId(), List.of(new QuestionsRequest.Question(
                    null, starter.prompt(), starter.multiple(), starter.quantities(), true,
                    starter.choices().stream()
                            .map(c -> new QuestionsRequest.Choice(null, c.name(), null, c.minutes(), true))
                            .toList())));
        }
        return business.getSlug();
    }

    @Transactional(readOnly = true)
    public AccountResponse account() {
        AccountPrincipal account = currentBusiness.account();
        BusinessEntity business = business();
        QueueEntity queue = queue();
        return new AccountResponse(
                account.getUsername(), account.owner(), business.getSlug(), business.getName(), business.getType(),
                business.getTiming(), business.getStatus() == BusinessStatus.LIVE,
                queue.getStatus() == QueueStatus.OPEN, queue.getId());
    }

    /** Drafts are visible only to the people setting them up. */
    @Transactional(readOnly = true)
    public PublicBusinessResponse publicPage(String slug) {
        BusinessEntity business = businessRepository
                .findBySlug(slug)
                .filter(b -> b.getStatus() == BusinessStatus.LIVE || currentBusiness.is(b.getId()))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "BUSINESS_NOT_FOUND", "There's no business at this address."));
        QueueEntity queue = queueOf(business.getId());
        return new PublicBusinessResponse(
                business.getSlug(), business.getName(), business.getType(),
                business.getStatus() == BusinessStatus.LIVE, queue.getStatus() == QueueStatus.OPEN, queue.getId(),
                tokenRepository.countByQueueIdAndStatus(queue.getId(), TokenStatus.WAITING),
                questionViews(business.getId()));
    }

    @Transactional(readOnly = true)
    public BusinessSetupResponse setup() {
        UUID businessId = currentBusiness.id();
        UUID queueId = queue().getId();
        Map<UUID, Set<UUID>> ticked = counterChoices.findByQueueId(queueId);
        // Ticks for removed choices stay in the table; the editor only knows current ones.
        Set<UUID> current = choices(businessId).stream().map(ChoiceEntity::getId).collect(Collectors.toSet());
        ticked.values().forEach(ids -> ids.retainAll(current));
        List<CounterEntity> counters = openCounters(queueId);
        return new BusinessSetupResponse(
                questionViews(businessId),
                counters.stream()
                        .map(c -> new BusinessSetupResponse.CounterView(
                                c.getId(), c.getLabel(), ticked.getOrDefault(c.getId(), Set.of())))
                        .toList(),
                uncovered(businessId, counters, ticked),
                staffUserRepository.findByBusinessIdOrderByUsernameAsc(businessId).stream()
                        .map(u -> new BusinessSetupResponse.StaffView(
                                u.getId(), u.getUsername(), u.getRole() == StaffRole.OWNER))
                        .toList());
    }

    @Transactional
    public void update(BusinessUpdateRequest request) {
        BusinessEntity business = business();
        boolean timingChanged = business.getTiming() != request.timing();
        if (timingChanged && tokenRepository.countByQueueIdAndStatusIn(queue().getId(), TokenStatus.ACTIVE) > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "QUEUE_NOT_EMPTY",
                    "You can change how visits run once the queue is empty.");
        }
        business.setName(request.name().trim());
        business.setTiming(request.timing());
    }

    @Transactional
    public void updateQuestions(QuestionsRequest request) {
        saveQuestions(currentBusiness.id(), request.questions());
    }

    @Transactional
    public void updateCounters(CountersRequest request) {
        saveCounters(queue().getId(), choices(currentBusiness.id()), request.counters());
    }

    @Transactional
    public void goLive() {
        List<CounterEntity> counters = openCounters(queue().getId());
        List<String> uncovered =
                uncovered(currentBusiness.id(), counters, counterChoices.findByQueueId(queue().getId()));
        if (!uncovered.isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "CHOICES_UNCOVERED",
                    "No counter handles: " + String.join(", ", uncovered) + ". Tick them for a counter first.");
        }
        business().setStatus(BusinessStatus.LIVE);
    }

    /** Stops or restarts new tickets. People already in line can still be called. */
    @Transactional
    public void setAccepting(boolean accepting) {
        queue().setStatus(accepting ? QueueStatus.OPEN : QueueStatus.PAUSED);
    }

    private void saveQuestions(UUID businessId, List<QuestionsRequest.Question> wanted) {
        Map<UUID, QuestionEntity> questions =
                byId(questionRepository.findByBusinessIdAndArchivedFalseOrderByPositionAsc(businessId),
                        QuestionEntity::getId);
        Map<UUID, ChoiceEntity> choices = byId(choices(businessId), ChoiceEntity::getId);
        List<ChoiceEntity> before = List.copyOf(choices.values());

        int questionPosition = 0;
        for (QuestionsRequest.Question q : wanted) {
            QuestionEntity question = takeOrNew(questions, q.id(), QuestionEntity::new);
            if (question.getId() == null) {
                question.setId(UUID.randomUUID());
                question.setBusinessId(businessId);
            }
            question.setPrompt(q.prompt().trim());
            question.setMultiple(q.multiple());
            question.setQuantities(q.multiple() && q.quantities());
            question.setRequired(q.required());
            question.setPosition(questionPosition++);
            questionRepository.saveAndFlush(question);

            int choicePosition = 0;
            for (QuestionsRequest.Choice c : q.choices()) {
                ChoiceEntity choice = takeOrNew(choices, c.id(), ChoiceEntity::new);
                if (choice.getId() == null) {
                    choice.setId(UUID.randomUUID());
                    choice.setQuestionId(question.getId());
                } else if (!choice.getQuestionId().equals(question.getId())) {
                    throw stale();
                }
                choice.setName(c.name().trim());
                choice.setPriceMinor(c.priceMinor());
                choice.setMinutes(c.minutes());
                choice.setAvailable(c.available());
                choice.setPosition(choicePosition++);
                choiceRepository.save(choice);
            }
        }
        requireNotSomeonesOnlyJob(businessId, before, choices);
        questions.values().forEach(q -> q.setArchived(true));
        choices.values().forEach(c -> c.setArchived(true));
    }

    /**
     * A counter with nothing ticked handles everything, so removing its last ticked choice would
     * silently send it every customer.
     */
    private void requireNotSomeonesOnlyJob(UUID businessId, List<ChoiceEntity> before, Map<UUID, ChoiceEntity> removed) {
        if (removed.isEmpty()) {
            return;
        }
        Set<UUID> removedQuestions = before.stream()
                .collect(Collectors.groupingBy(ChoiceEntity::getQuestionId))
                .entrySet().stream()
                .filter(e -> e.getValue().stream().allMatch(c -> removed.containsKey(c.getId())))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        UUID queueId = queueOf(businessId).getId();
        Map<UUID, Set<UUID>> ticked = counterChoices.findByQueueId(queueId);
        for (CounterEntity counter : openCounters(queueId)) {
            Set<UUID> own = ticked.getOrDefault(counter.getId(), Set.of());
            for (ChoiceEntity choice : removed.values()) {
                boolean onlyJob = own.contains(choice.getId())
                        && before.stream()
                                .filter(c -> c.getQuestionId().equals(choice.getQuestionId()))
                                .filter(c -> own.contains(c.getId()))
                                .allMatch(c -> removed.containsKey(c.getId()));
                if (onlyJob && !removedQuestions.contains(choice.getQuestionId())) {
                    throw new ApiException(
                            HttpStatus.CONFLICT, "CHOICE_IN_USE",
                            counter.getLabel() + " only handles " + choice.getName()
                                    + ". Change what it handles before removing that.");
                }
            }
        }
    }

    private void saveCounters(UUID queueId, List<ChoiceEntity> choices, List<CountersRequest.Counter> wanted) {
        queueRepository.findByIdForUpdate(queueId);
        Map<UUID, CounterEntity> counters = byId(openCounters(queueId), CounterEntity::getId);
        Set<UUID> known = choices.stream().map(ChoiceEntity::getId).collect(Collectors.toSet());
        List<CounterEntity> saved = new ArrayList<>();
        for (CountersRequest.Counter c : wanted) {
            CounterEntity counter = takeOrNew(counters, c.id(), CounterEntity::new);
            if (counter.getId() == null) {
                counter.setId(UUID.randomUUID());
                counter.setQueueId(queueId);
                counter.setActive(true);
            }
            if (!known.containsAll(c.choiceIds())) {
                throw stale();
            }
            counter.setLabel(c.label().trim());
            counter.setPosition(saved.size() + 1);
            saved.add(counterRepository.save(counter));
        }
        for (CounterEntity closing : counters.values()) {
            if (tokenRepository.countByQueueIdAndStatusInAndAssignedCounterId(
                            queueId, TokenStatus.ACTIVE, closing.getId())
                    > 0) {
                throw new ApiException(
                        HttpStatus.CONFLICT, "COUNTER_IN_USE",
                        closing.getLabel() + " still has customers. Move or finish them before removing it.");
            }
            closing.setActive(false);
        }
        counterRepository.flush();
        for (int i = 0; i < saved.size(); i++) {
            counterChoices.replace(saved.get(i).getId(), wanted.get(i).choiceIds());
        }
    }

    private List<String> uncovered(UUID businessId, List<CounterEntity> counters, Map<UUID, Set<UUID>> ticked) {
        return ChoiceRules.uncovered(
                choices(businessId),
                counters.stream().map(c -> ticked.getOrDefault(c.getId(), Set.of())).toList());
    }

    private List<QuestionView> questionViews(UUID businessId) {
        List<ChoiceEntity> choices = choices(businessId);
        return questionRepository.findByBusinessIdAndArchivedFalseOrderByPositionAsc(businessId).stream()
                .map(q -> new QuestionView(
                        q.getId(), q.getPrompt(), q.isMultiple(), q.isQuantities(), q.isRequired(),
                        choices.stream()
                                .filter(c -> c.getQuestionId().equals(q.getId()))
                                .map(c -> new QuestionView.ChoiceView(
                                        c.getId(), c.getName(), c.getPriceMinor(), c.getMinutes(), c.isAvailable()))
                                .toList()))
                .toList();
    }

    private List<ChoiceEntity> choices(UUID businessId) {
        return choiceRepository.findByQuestionIdInAndArchivedFalseOrderByPositionAsc(
                questionRepository.findByBusinessIdAndArchivedFalseOrderByPositionAsc(businessId).stream()
                        .map(QuestionEntity::getId)
                        .toList());
    }

    private List<CounterEntity> openCounters(UUID queueId) {
        return counterRepository.findByQueueIdAndActiveTrueOrderByPositionAscIdAsc(queueId);
    }

    private BusinessEntity business() {
        return businessRepository.findById(currentBusiness.id()).orElseThrow();
    }

    private QueueEntity queue() {
        return queueOf(currentBusiness.id());
    }

    private QueueEntity queueOf(UUID businessId) {
        return queueRepository.findFirstByBusinessIdOrderByCreatedAtAsc(businessId).orElseThrow();
    }

    private void requireInvite(String code) {
        String expected = properties.signup() == null ? null : properties.signup().inviteCode();
        if (expected == null || expected.isBlank()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SIGNUP_CLOSED", "New businesses can't sign up right now.");
        }
        if (!MessageDigest.isEqual(
                expected.trim().getBytes(StandardCharsets.UTF_8), code.trim().getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INVITE_INVALID", "That invite code isn't right.");
        }
    }

    private String freeSlug(String name) {
        String base = slugOf(name);
        String slug = base;
        for (int n = 2; businessRepository.existsBySlug(slug); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }

    /** "Café Blue & Co." becomes "cafe-blue-co". Names with no Latin letters fall back to "shop". */
    static String slugOf(String name) {
        String slug = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("['’]", "")
                .replaceAll("[^a-z0-9]+", "-");
        slug = slug.substring(0, Math.min(slug.length(), 48)).replaceAll("^-|-$", "");
        return slug.isEmpty() ? "shop" : slug;
    }

    private static String validZone(String zone) {
        try {
            return ZoneId.of(zone).getId();
        } catch (DateTimeException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TIMEZONE_INVALID", "Unknown time zone");
        }
    }

    private static <T> Map<UUID, T> byId(List<T> rows, Function<T, UUID> id) {
        return rows.stream().collect(Collectors.toMap(id, Function.identity()));
    }

    /** Takes the saved row out of the map, so what's left at the end is what was removed. */
    private static <T> T takeOrNew(Map<UUID, T> saved, UUID id, Supplier<T> create) {
        if (id == null) {
            return create.get();
        }
        T row = saved.remove(id);
        if (row == null) {
            throw stale();
        }
        return row;
    }

    private static ApiException stale() {
        return new ApiException(
                HttpStatus.CONFLICT, "SETUP_CHANGED", "This was changed somewhere else. Reload the page and try again.");
    }
}
