package com.digitalqueue.api;

import com.digitalqueue.api.dto.CounterCountRequest;
import com.digitalqueue.service.CounterManagementService;
import com.digitalqueue.service.CurrentBusiness;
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

@RestController
@RequestMapping("/api/v1/admin/queues")
@Profile("local")
public class AdminQueueController {

    private final CounterManagementService counterManagementService;
    private final CurrentBusiness currentBusiness;

    public AdminQueueController(
            CounterManagementService counterManagementService, CurrentBusiness currentBusiness) {
        this.currentBusiness = currentBusiness;
        this.counterManagementService = counterManagementService;
    }

    @GetMapping("/{queueId}/counters/count")
    public Map<String, Integer> count(@PathVariable UUID queueId) {
        currentBusiness.requireQueue(queueId);
        return Map.of("count", counterManagementService.activeCounterCount(queueId));
    }

    @PostMapping("/{queueId}/counters/count")
    public Map<String, Integer> setCount(@PathVariable UUID queueId, @Valid @RequestBody CounterCountRequest request) {
        currentBusiness.requireQueue(queueId);
        int count = counterManagementService.setActiveCounterCount(queueId, request.count());
        return Map.of("count", count);
    }
}