package com.digitalqueue.service;

import com.digitalqueue.config.AccountPrincipal;
import com.digitalqueue.config.DigitalQueueProperties;
import com.digitalqueue.domain.StaffRole;
import com.digitalqueue.exception.ApiException;
import com.digitalqueue.persistence.entity.StaffUserEntity;
import com.digitalqueue.persistence.repo.StaffUserRepository;
import java.util.Locale;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign-ins. The two logins from configuration belong to the demo business; the rest are in the database. */
@Service
@Profile("local")
public class AccountService implements UserDetailsService {

    public static final UUID DEMO_BUSINESS_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private final StaffUserRepository staffUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final DigitalQueueProperties properties;
    private final String demoStaffHash;
    private final String demoOwnerHash;

    public AccountService(
            StaffUserRepository staffUserRepository,
            PasswordEncoder passwordEncoder,
            DigitalQueueProperties properties) {
        this.staffUserRepository = staffUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.demoStaffHash = passwordEncoder.encode(properties.staff().password());
        this.demoOwnerHash = passwordEncoder.encode(properties.admin().password());
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        if (username.equals(properties.admin().username())) {
            return new AccountPrincipal(username, demoOwnerHash, StaffRole.OWNER, DEMO_BUSINESS_ID);
        }
        if (username.equals(properties.staff().username())) {
            return new AccountPrincipal(username, demoStaffHash, StaffRole.STAFF, DEMO_BUSINESS_ID);
        }
        StaffUserEntity user = staffUserRepository
                .findByUsername(username.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
        return new AccountPrincipal(user.getUsername(), user.getPasswordHash(), user.getRole(), user.getBusinessId());
    }

    @Transactional
    public void create(UUID businessId, String rawUsername, String password, StaffRole role) {
        String username = rawUsername.toLowerCase(Locale.ROOT);
        if (username.equalsIgnoreCase(properties.admin().username())
                || username.equalsIgnoreCase(properties.staff().username())
                || staffUserRepository.existsByUsername(username)) {
            throw new ApiException(HttpStatus.CONFLICT, "USERNAME_TAKEN", "That username is taken. Try another.");
        }
        StaffUserEntity user = new StaffUserEntity();
        user.setId(UUID.randomUUID());
        user.setBusinessId(businessId);
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        staffUserRepository.save(user);
    }

    @Transactional
    public void removeStaff(UUID businessId, UUID userId) {
        StaffUserEntity user = staffUserRepository
                .findById(userId)
                .filter(u -> u.getBusinessId().equals(businessId) && u.getRole() == StaffRole.STAFF)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STAFF_NOT_FOUND", "Staff login not found"));
        staffUserRepository.delete(user);
    }
}
