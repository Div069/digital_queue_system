package com.digitalqueue.service;

import com.digitalqueue.domain.TokenStatus;
import com.digitalqueue.persistence.entity.TokenEntity;
import com.digitalqueue.persistence.repo.TokenRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@org.springframework.context.annotation.Profile("local")
public class QueueProjectionService {

    private static final Logger log = LoggerFactory.getLogger(QueueProjectionService.class);

    private static final String VERSION_KEY = "queue:%s:version";
    private static final String WAITING_KEY = "queue:%s:waiting";

    private final StringRedisTemplate redis;
    private final TokenRepository tokenRepository;

    public QueueProjectionService(StringRedisTemplate redis, TokenRepository tokenRepository) {
        this.redis = redis;
        this.tokenRepository = tokenRepository;
    }

    public void onQueueChanged(UUID queueId) {
        redis.opsForValue().increment(String.format(VERSION_KEY, queueId));
        String waitingKey = String.format(WAITING_KEY, queueId);
        redis.delete(waitingKey);
        for (TokenEntity token : tokenRepository.findByQueueIdAndStatusOrderBySortScoreAsc(
                queueId, TokenStatus.WAITING)) {
            redis.opsForZSet().add(waitingKey, token.getId().toString(), token.getSortScore());
        }
    }

    public long getVersion(UUID queueId) {
        try {
            String v = redis.opsForValue().get(String.format(VERSION_KEY, queueId));
            return v == null ? 0L : Long.parseLong(v);
        } catch (Exception ex) {
            log.warn("Redis getVersion failed queueId={}: {}", queueId, ex.toString());
            return 0L;
        }
    }

    public Long rankInRedis(UUID queueId, UUID tokenId) {
        try {
            Long rank = redis.opsForZSet().rank(String.format(WAITING_KEY, queueId), tokenId.toString());
            return rank == null ? null : rank + 1;
        } catch (Exception ex) {
            log.warn("Redis rank failed queueId={} tokenId={}: {}", queueId, tokenId, ex.toString());
            return null;
        }
    }
}