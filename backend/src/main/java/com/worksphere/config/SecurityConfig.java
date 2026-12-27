package com.worksphere.config;

import com.worksphere.security.AuthRateLimitFilter;
import com.worksphere.security.AvatarUploadRateLimitFilter;
import com.worksphere.security.CustomUserDetailsService;
import com.worksphere.security.JwtAuthenticationFilter;
import com.worksphere.security.RestAccessDeniedHandler;
import com.worksphere.security.RestAuthEntryPoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import java.time.Clock;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final int BCRYPT_STRENGTH = 12;
    private static final String CONTENT_SECURITY_POLICY =
            "default-src 'self'; "
                    + "script-src 'self'; "
                    + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
                    + "font-src 'self' https://fonts.gstatic.com; "
                    + "img-src 'self' data: blob:; "
                    + "connect-src 'self'; "
                    + "frame-ancestors 'none'; "
                    + "base-uri 'self'; "
                    + "form-action 'self'";
    private static final String PERMISSIONS_POLICY =
            "camera=(), microphone=(), geolocation=(), payment=(), usb=()";

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(BCRYPT_STRENGTH);
    }

    @Bean
    public AuthRateLimitFilter authRateLimitFilter(
            @Value("${app.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.security.rate-limit.login.max-requests:10}") int loginMaxRequests,
            @Value("${app.security.rate-limit.login.window-seconds:60}") long loginWindowSeconds,
            @Value("${app.security.rate-limit.refresh.max-requests:30}") int refreshMaxRequests,
            @Value("${app.security.rate-limit.refresh.window-seconds:60}") long refreshWindowSeconds,
            @Value("${app.security.rate-limit.forgot-password.max-requests:5}") int forgotMaxRequests,
            @Value("${app.security.rate-limit.forgot-password.window-seconds:60}") long forgotWindowSeconds,
            @Value("${app.security.rate-limit.reset-password.max-requests:10}") int resetMaxRequests,
            @Value("${app.security.rate-limit.reset-password.window-seconds:60}") long resetWindowSeconds,
            @Value("${app.security.rate-limit.max-buckets:10000}") int maxBuckets
    ) {
        return new AuthRateLimitFilter(
                enabled,
                loginMaxRequests,
                loginWindowSeconds,
                refreshMaxRequests,
                refreshWindowSeconds,
                forgotMaxRequests,
                forgotWindowSeconds,
                resetMaxRequests,
                resetWindowSeconds,
                maxBuckets,
                Clock.systemUTC()
        );
    }

    @Bean
    public FilterRegistrationBean<AuthRateLimitFilter> authRateLimitFilterRegistration(
            AuthRateLimitFilter authRateLimitFilter
    ) {
        // Prevent duplicate servlet-container execution; filter runs once inside Spring Security chain
        FilterRegistrationBean<AuthRateLimitFilter> registration =
                new FilterRegistrationBean<>(authRateLimitFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public AvatarUploadRateLimitFilter avatarUploadRateLimitFilter(
            @Value("${app.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.security.rate-limit.avatar-upload.max-requests:10}") int maxRequests,
            @Value("${app.security.rate-limit.avatar-upload.window-seconds:60}") long windowSeconds,
            @Value("${app.security.rate-limit.max-buckets:10000}") int maxBuckets
    ) {
        return new AvatarUploadRateLimitFilter(
                enabled,
                maxRequests,
                windowSeconds,
                maxBuckets,
                Clock.systemUTC()
        );
    }

    @Bean
    public FilterRegistrationBean<AvatarUploadRateLimitFilter> avatarUploadRateLimitFilterRegistration(
            AvatarUploadRateLimitFilter avatarUploadRateLimitFilter
    ) {
        // Prevent duplicate servlet-container execution; filter runs once after JwtAuthenticationFilter
        FilterRegistrationBean<AvatarUploadRateLimitFilter> registration =
                new FilterRegistrationBean<>(avatarUploadRateLimitFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @Profile("!test")
    public DaoAuthenticationProvider daoAuthenticationProvider(
            CustomUserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    @Profile("!test")
    public AuthenticationManager authenticationManager(DaoAuthenticationProvider daoAuthenticationProvider) {
        // Explicit ProviderManager avoids recursive delegation from AuthenticationConfiguration proxy
        return new ProviderManager(daoAuthenticationProvider);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthRateLimitFilter authRateLimitFilter,
            AvatarUploadRateLimitFilter avatarUploadRateLimitFilter,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RestAuthEntryPoint authEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            @Value("${app.cookie.secure:true}") boolean cookieSecure,
            @Value("${app.cookie.same-site:Lax}") String cookieSameSite
    ) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokenRepository.setCookieCustomizer(cookie -> cookie
                .path("/")
                .secure(cookieSecure)
                .sameSite(cookieSameSite));

        CsrfTokenRequestAttributeHandler requestHandler = new CsrfTokenRequestAttributeHandler();

        http
                .cors(Customizer.withDefaults())
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(referrer -> referrer
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(permissions -> permissions.policy(PERMISSIONS_POLICY)))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(requestHandler)
                        // Enforce CSRF strictly on cookie-authenticated auth endpoints (/refresh, /logout).
                        // /login, /forgot-password, /reset-password/validate, and /reset-password do not authenticate via ambient cookies.
                        // Resource endpoints authenticate exclusively via Authorization: Bearer JWT headers.
                        .ignoringRequestMatchers(
                                "/api/auth/login",
                                "/api/auth/forgot-password",
                                "/api/auth/reset-password/validate",
                                "/api/auth/reset-password",
                                "/api/tasks/**",
                                "/api/admin/**",
                                "/api/teams/**",
                                "/api/projects/**",
                                "/api/profile/**"))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/forgot-password",
                                "/api/auth/reset-password/validate",
                                "/api/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        // Self-service profile personalization & authorized avatar retrieval
                        .requestMatchers("/api/profile/**").authenticated()
                        // Admin-only user management & system administration
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Teams & team membership (ADMIN & MANAGER read; ADMIN only write/membership)
                        .requestMatchers(HttpMethod.GET, "/api/teams/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers("/api/teams/**").hasRole("ADMIN")
                        // Projects (object-level scoping enforced in service layer)
                        .requestMatchers(HttpMethod.GET, "/api/projects/**").hasAnyRole("ADMIN", "MANAGER", "EMPLOYEE")
                        .requestMatchers("/api/projects/**").hasAnyRole("ADMIN", "MANAGER")
                        // Tasks (object-level scoping enforced in service layer)
                        .requestMatchers(HttpMethod.GET, "/api/tasks/**").hasAnyRole("ADMIN", "MANAGER", "EMPLOYEE")
                        .requestMatchers(HttpMethod.PATCH, "/api/tasks/*/status").hasAnyRole("ADMIN", "MANAGER", "EMPLOYEE")
                        .requestMatchers(HttpMethod.POST, "/api/tasks/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.PUT, "/api/tasks/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.PATCH, "/api/tasks/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.DELETE, "/api/tasks/**").hasAnyRole("ADMIN", "MANAGER")
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(authRateLimitFilter, JwtAuthenticationFilter.class)
                .addFilterAfter(avatarUploadRateLimitFilter, JwtAuthenticationFilter.class);

        return http.build();
    }
}
