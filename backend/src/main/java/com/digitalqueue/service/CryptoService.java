package com.digitalqueue.service;

import com.digitalqueue.config.DigitalQueueProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
@org.springframework.context.annotation.Profile("local")
public class CryptoService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final byte[] phonePepper;
    private final byte[] claimSecret;

    public CryptoService(DigitalQueueProperties properties) {
        this.phonePepper = properties.crypto().phonePepper().getBytes(StandardCharsets.UTF_8);
        this.claimSecret = properties.crypto().claimHmacSecret().getBytes(StandardCharsets.UTF_8);
    }

    public String newAccessSecretPlaintext() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashAccessSecret(String plaintext) {
        return sha256Hex(plaintext);
    }

    public boolean verifyAccessSecret(String plaintext, String hash) {
        return MessageDigest.isEqual(hashAccessSecret(plaintext).getBytes(StandardCharsets.UTF_8),
                hash.getBytes(StandardCharsets.UTF_8));
    }

    public String hashPhone(String phoneE164) {
        return hmacSha256Hex(phonePepper, phoneE164.trim());
    }

    public String signClaim(UUID claimId) {
        return hmacSha256Hex(claimSecret, claimId.toString());
    }

    public boolean verifyClaimSignature(UUID claimId, String tag) {
        return MessageDigest.isEqual(signClaim(claimId).getBytes(StandardCharsets.UTF_8),
                tag.getBytes(StandardCharsets.UTF_8));
    }

    /** 8-char code shown on customer phone + entered by staff (derived from claim id). */
    public String verificationCodeForClaim(UUID claimId) {
        char[] alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
        byte[] digest = hmacSha256Bytes(claimSecret, "claim-vc:" + claimId);
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            int idx = (digest[i] & 0xff) % alphabet.length;
            sb.append(alphabet[idx]);
        }
        return sb.toString();
    }

    public String normalizeVerificationCode(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    public String hashVerificationCode(String plaintext) {
        String normalized = normalizeVerificationCode(plaintext);
        return hmacSha256Hex(claimSecret, "vc:" + normalized);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hmacSha256Hex(byte[] key, String message) {
        return HexFormat.of().formatHex(hmacSha256Bytes(key, message));
    }

    private static byte[] hmacSha256Bytes(byte[] key, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}