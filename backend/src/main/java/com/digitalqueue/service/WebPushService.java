package com.digitalqueue.service;

import com.digitalqueue.config.DigitalQueueProperties;
import com.digitalqueue.persistence.entity.PushSubscriptionEntity;
import com.digitalqueue.persistence.entity.TokenEntity;
import com.digitalqueue.persistence.repo.PushSubscriptionRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Subscription;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
@org.springframework.context.annotation.Profile("local")
public class WebPushService {

    private static final Logger log = LoggerFactory.getLogger(WebPushService.class);

    static {
        if (java.security.Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            java.security.Security.addProvider(new BouncyCastleProvider());
        }
    }

    private final PushSubscriptionRepository pushSubscriptionRepository;
    private final DigitalQueueProperties properties;
    private volatile PushService pushService;

    public WebPushService(PushSubscriptionRepository pushSubscriptionRepository, DigitalQueueProperties properties) {
        this.pushSubscriptionRepository = pushSubscriptionRepository;
        this.properties = properties;
    }

    public String publicKey() {
        var wp = properties.webPush();
        return wp != null && wp.publicKey() != null && !wp.publicKey().isBlank() ? wp.publicKey() : null;
    }

    public boolean isConfigured() {
        return publicKey() != null;
    }

    public void saveSubscription(UUID tokenId, String endpoint, String p256dh, String auth) {
        PushSubscriptionEntity entity = new PushSubscriptionEntity();
        entity.setId(UUID.randomUUID());
        entity.setTokenId(tokenId);
        entity.setEndpoint(endpoint);
        entity.setP256dhKey(p256dh);
        entity.setAuthKey(auth);
        entity.setCreatedAt(Instant.now());
        pushSubscriptionRepository
                .findByTokenId(tokenId)
                .stream()
                .filter(s -> s.getEndpoint().equals(endpoint))
                .findFirst()
                .ifPresent(existing -> entity.setId(existing.getId()));
        pushSubscriptionRepository.save(entity);
    }

    public void notifyCalled(TokenEntity token, String counterLabel) {
        if (!isConfigured()) {
            return;
        }
        List<PushSubscriptionEntity> subs = pushSubscriptionRepository.findByTokenId(token.getId());
        if (subs.isEmpty()) {
            return;
        }
        String payload =
                "{\"title\":\"You're up!\",\"body\":\""
                        + token.getDisplayNumber()
                        + " — go to "
                        + (counterLabel != null ? counterLabel : "the counter")
                        + ".\",\"tag\":\"called-"
                        + token.getId()
                        + "\"}";
        PushService service = pushService();
        if (service == null) {
            return;
        }
        for (PushSubscriptionEntity sub : subs) {
            try {
                Subscription subscription = new Subscription(sub.getEndpoint(), new Subscription.Keys(sub.getP256dhKey(), sub.getAuthKey()));
                Notification notification = new Notification(subscription, payload);
                service.send(notification);
            } catch (Exception e) {
                log.warn("Web push failed for token {}: {}", token.getId(), e.getMessage());
            }
        }
    }

    private PushService pushService() {
        if (pushService != null) {
            return pushService;
        }
        var wp = properties.webPush();
        if (wp == null || wp.publicKey() == null || wp.privateKey() == null) {
            return null;
        }
        if (wp.publicKey().isBlank() || wp.privateKey().isBlank()) {
            return null;
        }
        try {
            pushService = new PushService(wp.publicKey(), wp.privateKey(), wp.subject());
            return pushService;
        } catch (Exception e) {
            log.warn("Web push not available: {}", e.getMessage());
            return null;
        }
    }
}