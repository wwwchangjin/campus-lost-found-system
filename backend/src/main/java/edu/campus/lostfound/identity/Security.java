package edu.campus.lostfound.identity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.SingleResultAuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
class Security {
    static final String SUBJECT = "accountId";

    @Bean
    HttpSessionCsrfTokenRepository csrfRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SecurityFilterChain web(HttpSecurity http, Accounts accounts, ObjectMapper json,
                            HttpSessionCsrfTokenRepository tokens, Environment environment) throws Exception {
        var profiles = Set.of(environment.getActiveProfiles());
        boolean synthetic = !profiles.isEmpty() && Set.of("local", "test").containsAll(profiles);
        // #91 is unresolved. Even a mixed production/local profile must fail closed.
        AuthorizationManager<RequestAuthorizationContext> handover = synthetic
                ? AuthorityAuthorizationManager.hasRole("R3") : SingleResultAuthorizationManager.denyAll();
        return http
            .securityContext(c -> c.securityContextRepository(new NullSecurityContextRepository()))
            .requestCache(c -> c.disable())
            .logout(c -> c.disable())
            .csrf(c -> c.csrfTokenRepository(tokens))
            .addFilterBefore(new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                        throws IOException, ServletException {
                    var session = req.getSession(false);
                    if (session != null && session.getAttribute(SUBJECT) instanceof UUID id) {
                        try {
                            var user = accounts.current(id);
                            if (user == null) {
                                session.invalidate();
                            } else {
                                var authorities = user.roles().stream()
                                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
                                SecurityContextHolder.getContext().setAuthentication(
                                        UsernamePasswordAuthenticationToken.authenticated(user, null, authorities));
                            }
                        } catch (DataAccessException ex) {
                            reject(res, json, Problem.unavailable());
                            return;
                        }
                    }
                    chain.doFilter(req, res);
                }
            }, AnonymousAuthenticationFilter.class)
            .authorizeHttpRequests(c -> c
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/v1/public/items", "/api/v1/public/items/{id}").permitAll()
                .requestMatchers("/api/v1/auth/login", "/api/v1/auth/me").permitAll()
                .requestMatchers("/api/v1/auth/logout").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/files").hasAnyRole("R2", "R3", "R4")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/files/{id}").hasAnyRole("R2", "R3", "R4")
                .requestMatchers(HttpMethod.GET, "/api/v1/files/{id}/content").permitAll()
                .requestMatchers("/api/v1/admin/**").hasRole("R4")
                .requestMatchers(HttpMethod.GET, "/api/v1/custody-records/handover-summaries").access(handover)
                .requestMatchers(HttpMethod.POST, "/api/v1/custody-records/*/handover").access(handover)
                .anyRequest().denyAll())
            .exceptionHandling(c -> c
                .authenticationEntryPoint((req,res,e) -> reject(res, json, unauthorized()))
                .accessDeniedHandler((req,res,e) -> reject(res, json,
                    e instanceof org.springframework.security.web.csrf.CsrfException
                        ? new Problem(403, "CSRF_INVALID", "安全令牌失效，请刷新页面")
                        : new Problem(403, "FORBIDDEN", "无此操作权限"))))
            .build();
    }

    static Problem unauthorized() {
        return new Problem(401, "AUTH_REQUIRED", "请先登录");
    }

    private static void reject(HttpServletResponse response, ObjectMapper mapper, Problem error) throws IOException {
        response.setStatus(error.status);
        response.setContentType("application/json;charset=UTF-8");
        response.getOutputStream().write(mapper.writeValueAsBytes(error.body));
    }
}
