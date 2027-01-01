package com.digitalqueue.api;

import com.digitalqueue.api.dto.PublicBoardResponse;
import com.digitalqueue.service.TokenService;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** TV and home page: read-only board with no customer details. */
@RestController
@RequestMapping("/api/v1/queues")
@Profile("local")
public class PublicQueueController {

    private final TokenService tokenService;

    public PublicQueueController(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @GetMapping("/{queueId}/display")
    public PublicBoardResponse display(@PathVariable UUID queueId) {
        return PublicBoardResponse.from(tokenService.getBoard(queueId));
    }
}