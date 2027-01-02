package com.digitalqueue.api;

import com.digitalqueue.api.dto.AcceptingRequest;
import com.digitalqueue.api.dto.AccountResponse;
import com.digitalqueue.api.dto.BusinessSetupResponse;
import com.digitalqueue.api.dto.BusinessUpdateRequest;
import com.digitalqueue.api.dto.CountersRequest;
import com.digitalqueue.api.dto.PublicBusinessResponse;
import com.digitalqueue.api.dto.QuestionsRequest;
import com.digitalqueue.api.dto.SignupRequest;
import com.digitalqueue.api.dto.SignupResponse;
import com.digitalqueue.api.dto.StaffRequest;
import com.digitalqueue.domain.StaffRole;
import com.digitalqueue.service.AccountService;
import com.digitalqueue.service.BusinessService;
import com.digitalqueue.service.CurrentBusiness;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sign-up, a business's public page, and the owner's settings for the business they're signed in to. */
@RestController
@RequestMapping("/api/v1")
@Profile("local")
public class BusinessController {

    private final BusinessService businessService;
    private final AccountService accountService;
    private final CurrentBusiness currentBusiness;

    public BusinessController(
            BusinessService businessService, AccountService accountService, CurrentBusiness currentBusiness) {
        this.businessService = businessService;
        this.accountService = accountService;
        this.currentBusiness = currentBusiness;
    }

    @PostMapping("/signup")
    public SignupResponse signUp(@Valid @RequestBody SignupRequest request) {
        return new SignupResponse(businessService.signUp(request));
    }

    @GetMapping("/businesses/{slug}")
    public PublicBusinessResponse page(@PathVariable String slug) {
        return businessService.publicPage(slug);
    }

    @GetMapping("/staff/me")
    public AccountResponse me() {
        return businessService.account();
    }

    @GetMapping("/admin/business")
    public BusinessSetupResponse setup() {
        return businessService.setup();
    }

    @PutMapping("/admin/business")
    public void update(@Valid @RequestBody BusinessUpdateRequest request) {
        businessService.update(request);
    }

    @PutMapping("/admin/business/questions")
    public void updateQuestions(@Valid @RequestBody QuestionsRequest request) {
        businessService.updateQuestions(request);
    }

    @PutMapping("/admin/business/counters")
    public void updateCounters(@Valid @RequestBody CountersRequest request) {
        businessService.updateCounters(request);
    }

    @PostMapping("/admin/business/go-live")
    public void goLive() {
        businessService.goLive();
    }

    @PostMapping("/admin/business/accepting")
    public void setAccepting(@RequestBody AcceptingRequest request) {
        businessService.setAccepting(request.accepting());
    }

    @PostMapping("/admin/staff")
    public void addStaff(@Valid @RequestBody StaffRequest request) {
        accountService.create(currentBusiness.id(), request.username(), request.password(), StaffRole.STAFF);
    }

    @DeleteMapping("/admin/staff/{userId}")
    public void removeStaff(@PathVariable UUID userId) {
        accountService.removeStaff(currentBusiness.id(), userId);
    }
}
