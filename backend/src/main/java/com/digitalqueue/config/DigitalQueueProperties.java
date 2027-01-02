package com.digitalqueue.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "digital-queue")
public record DigitalQueueProperties(
        Staff staff, Admin admin, Crypto crypto, Claim claim, Kafka kafka, WebPush webPush, Signup signup) {
    public record Staff(String username, String password) {}

    public record Admin(String username, String password) {}

    public record Crypto(String phonePepper, String claimHmacSecret) {}

    public record Claim(int graceMinutes) {}

    /** Owners need this code to create a business. Blank closes sign-up. */
    public record Signup(String inviteCode) {}

    public record Kafka(String topic) {}

    /** Base64url VAPID keys — set in application-local.yml for background push (Chrome/Android). */
    public record WebPush(String publicKey, String privateKey, String subject) {}
}