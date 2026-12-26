package com.digitalqueue.service;

import com.digitalqueue.domain.QueueStatus;
import com.digitalqueue.persistence.entity.QueueEntity;
import com.digitalqueue.persistence.repo.QueueRepository;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class AutoCallNextScheduler {

    private final QueueRepository queueRepository;
    private final TokenService tokenService;

    public AutoCallNextScheduler(QueueRepository queueRepository, TokenService tokenService) {
        this.queueRepository = queueRepository;
        this.tokenService = tokenService;
    }

    @Scheduled(fixedDelay = 2000)
    public void tick() {
        List<QueueEntity> open = queueRepository.findAll().stream()
                .filter(q -> q.getStatus() == QueueStatus.OPEN)
                .toList();
        for (QueueEntity queue : open) {
            tokenService.tryAutoCallWhenReady(queue.getId());
        }
    }
}