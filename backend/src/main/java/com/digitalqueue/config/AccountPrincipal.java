package com.digitalqueue.config;

import com.digitalqueue.domain.StaffRole;
import java.util.UUID;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

/** A signed-in person and the one business they belong to. */
public class AccountPrincipal extends User {

    private final UUID businessId;
    private final boolean owner;

    public AccountPrincipal(String username, String passwordHash, StaffRole role, UUID businessId) {
        super(
                username,
                passwordHash,
                role == StaffRole.OWNER
                        ? AuthorityUtils.createAuthorityList("ROLE_ADMIN", "ROLE_STAFF")
                        : AuthorityUtils.createAuthorityList("ROLE_STAFF"));
        this.businessId = businessId;
        this.owner = role == StaffRole.OWNER;
    }

    public UUID businessId() {
        return businessId;
    }

    public boolean owner() {
        return owner;
    }
}
