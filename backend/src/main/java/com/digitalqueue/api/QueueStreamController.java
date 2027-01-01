package com.digitalqueue.api;

import com.digitalqueue.api.dto.PublicBoardResponse;
import com.digitalqueue.service.QueueEventNotifier;
import com.digitalqueue.service.TokenService;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/queues")
@Profile("local")
public class QueueStreamController {

    private final QueueEventNotifier notifier;
    private final TokenService tokenService;
    private final ScheduledExecutorService heartbeat =
            Executors.newSingleThreadScheduledExecutor(r -> new Thread(r, "sse-heartbeat"));

    public QueueStreamController(QueueEventNotifier notifier, TokenService tokenService) {
        this.notifier = notifier;
        this.tokenService = tokenService;
    }

    @GetMapping("/{queueId}/stream")
    public SseEmitter stream(@PathVariable UUID queueId) throws IOException {
        SseEmitter emitter = notifier.subscribe(queueId);
        emitter.send(SseEmitter.event()
                .name("board")
                .data(PublicBoardResponse.from(tokenService.getBoard(queueId))));
        heartbeat.scheduleAtFixedRate(() -> {
            try {
                emitter.send(SseEmitter.event().name("ping").data("ok"));
            } catch (IOException ignored) {
                emitter.complete();
            }
        }, 15, 15, TimeUnit.SECONDS);
        return emitter;
    }
}