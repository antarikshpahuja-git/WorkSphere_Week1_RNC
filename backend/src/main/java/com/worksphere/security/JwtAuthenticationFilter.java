package com.worksphere.security;

import com.worksphere.entity.UserEntity;
import com.worksphere.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Authenticates Bearer JWT access tokens on each request, verifying signature, expiration,
 * active account status, and current database token_version.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final ObjectProvider<UserRepository> userRepositoryProvider;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            ObjectProvider<UserRepository> userRepositoryProvider
    ) {
        this.jwtService = jwtService;
        this.userRepositoryProvider = userRepositoryProvider;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        UserRepository userRepository = userRepositoryProvider.getIfAvailable();
        if (userRepository == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawToken = header.substring(BEARER_PREFIX.length()).trim();
        Optional<JwtService.VerifiedAccessToken> parsed = jwtService.verifyAndParse(rawToken);
        if (parsed.isEmpty()) {
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }

        JwtService.VerifiedAccessToken claims = parsed.get();
        Optional<UserEntity> userOpt = userRepository.findById(claims.userId());
        if (userOpt.isEmpty()) {
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }

        UserEntity user = userOpt.get();
        // Reject deactivated users or tokens minted before a logout / revocation / role change
        if (!user.isActive() || user.getTokenVersion() != claims.tokenVersion()) {
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }

        // Always populate authorities from the database role, never solely from JWT claims
        AuthenticatedUser principal = new AuthenticatedUser(user);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities()
        );
        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(auth);

        filterChain.doFilter(request, response);
    }
}
