package com.digitalqueue.api;

import com.digitalqueue.api.dto.EnrollRequest;
import com.digitalqueue.api.dto.EnrollResponse;
import com.digitalqueue.api.dto.PushSubscribeRequest;
import com.digitalqueue.api.dto.TokenViewResponse;
import java.util.Map;
import com.digitalqueue.service.TokenService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Profile("local")
public class CustomerTokenController {

    public static final String ACCESS_SECRET_HEADER = "X-Customer-Access-Secret";

    private final TokenService tokenService;

    public CustomerTokenController(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @PostMapping("/queues/{queueId}/tokens")
    public EnrollResponse enroll(@PathVariable UUID queueId, @Valid @RequestBody EnrollRequest request) {
        return tokenService.enroll(
                queueId, request.displayName(), request.phone(), request.serviceNote());
    }

    @GetMapping("/push/vapid-public-key")
    public Map<String, String> vapidPublicKey() {
        String key = tokenService.pushPublicKey();
        return key != null ? Map.of("publicKey", key) : Map.of();
    }

    @PostMapping("/tokens/{tokenId}/push-subscription")
    public void pushSubscribe(
            @PathVariable UUID tokenId,
            @RequestHeader(ACCESS_SECRET_HEADER) String accessSecret,
            @Valid @RequestBody PushSubscribeRequest request) {
        tokenService.subscribePush(tokenId, accessSecret, request.endpoint(), request.p256dh(), request.auth());
    }

    @GetMapping("/tokens/{tokenId}")
    public TokenViewResponse get(
            @PathVariable UUID tokenId,
            @RequestHeader(ACCESS_SECRET_HEADER) String accessSecret) {
        return tokenService.getToken(tokenId, accessSecret);
    }

    @PostMapping("/tokens/{tokenId}/cancel")
    public void cancel(
            @PathVariable UUID tokenId,
            @RequestHeader(ACCESS_SECRET_HEADER) String accessSecret) {
        tokenService.cancel(tokenId, accessSecret);
    }
}