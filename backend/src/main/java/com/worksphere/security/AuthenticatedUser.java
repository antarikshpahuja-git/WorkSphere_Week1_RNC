package com.worksphere.security;

import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Spring Security principal backed strictly by a PostgreSQL UserEntity.
 */
public class AuthenticatedUser implements UserDetails {

    private final Long id;
    private final String fullName;
    private final String email;
    private final String passwordHash;
    private final RoleName role;
    private final String jobTitle;
    private final boolean active;
    private final int tokenVersion;
    private final Collection<? extends GrantedAuthority> authorities;

    public AuthenticatedUser(UserEntity entity) {
        this.id = entity.getId();
        this.fullName = entity.getFullName();
        this.email = entity.getEmail();
        this.passwordHash = entity.getPasswordHash();
        this.role = entity.getRole().getName();
        this.jobTitle = entity.getJobTitle();
        this.active = entity.isActive();
        this.tokenVersion = entity.getTokenVersion();
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + this.role.name()));
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public RoleName getRole() {
        return role;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public boolean isActive() {
        return active;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return active;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
