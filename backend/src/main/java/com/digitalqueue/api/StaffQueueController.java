package com.digitalqueue.api;

import com.digitalqueue.api.dto.AssignCounterRequest;
import com.digitalqueue.api.dto.CallNextRequest;
import com.digitalqueue.api.dto.CallNextResponse;
import com.digitalqueue.api.dto.MinutesRequest;
import com.digitalqueue.api.dto.QueueBoardResponse;
import com.digitalqueue.api.dto.VerifyCodeRequest;
import com.digitalqueue.service.CurrentBusiness;
import com.digitalqueue.service.TokenService;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Staff-facing queue operations (board, timers, call, verify). */
@RestController
@RequestMapping("/api/v1/staff")
@Profile("local")
public class StaffQueueController {

    private final TokenService tokenService;
    private final CurrentBusiness currentBusiness;

    public StaffQueueController(TokenService tokenService, CurrentBusiness currentBusiness) {
        this.currentBusiness = currentBusiness;
        this.tokenService = tokenService;
    }

    @GetMapping("/queues/{queueId}/board")
    public QueueBoardResponse board(@PathVariable UUID queueId) {
        currentBusiness.requireQueue(queueId);
        return tokenService.getBoard(queueId);
    }

    @PostMapping("/queues/{queueId}/call-next")
    public CallNextResponse callNext(@PathVariable UUID queueId, @RequestBody CallNextRequest request) {
        currentBusiness.requireQueue(queueId);
        return tokenService.callNext(queueId, request.counterId());
    }

    @PostMapping("/queues/{queueId}/clear")
    public Map<String, Integer> clearQueue(@PathVariable UUID queueId) {
        currentBusiness.requireQueue(queueId);
        return Map.of("cleared", tokenService.clearActiveQueue(queueId));
    }

    @PostMapping("/verify-code")
    public void verifyCode(@Valid @RequestBody VerifyCodeRequest request) {
        tokenService.arriveByCode(currentBusiness.id(), request.code());
    }

    /** For a called customer who can't show their code. */
    @PostMapping("/tokens/{tokenId}/arrive")
    public void arrive(@PathVariable UUID tokenId) {
        currentBusiness.requireToken(tokenId);
        tokenService.arrive(tokenId);
    }

    @PostMapping("/tokens/{tokenId}/finish")
    public void finish(@PathVariable UUID tokenId) {
        currentBusiness.requireToken(tokenId);
        tokenService.finish(tokenId);
    }

    @PostMapping("/tokens/{tokenId}/no-show")
    public void noShow(@PathVariable UUID tokenId) {
        currentBusiness.requireToken(tokenId);
        tokenService.noShow(tokenId);
    }

    @PostMapping("/tokens/{tokenId}/publish-wait")
    public void publishWait(@PathVariable UUID tokenId, @Valid @RequestBody MinutesRequest request) {
        currentBusiness.requireToken(tokenId);
        tokenService.publishWaitEstimate(tokenId, request.minutes());
    }

    @PostMapping("/tokens/{tokenId}/assigned-counter")
    public void assignCounter(@PathVariable UUID tokenId, @Valid @RequestBody AssignCounterRequest request) {
        currentBusiness.requireToken(tokenId);
        tokenService.setAssignedCounter(tokenId, request.counterId());
    }
}