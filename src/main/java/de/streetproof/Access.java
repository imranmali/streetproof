package de.streetproof;

import static de.streetproof.Api.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import org.springframework.http.ResponseCookie;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
class Access {
    @Bean
    SecurityFilterChain security(HttpSecurity security) throws Exception {
        return security.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
    }

    @Bean
    OncePerRequestFilter accessFilter(ObjectMapper json, Store store,
            @Value("${streetproof.mode}") String mode,
            @Value("${streetproof.surface}") String surface,
            @Value("${STREETPROOF_ISSUER:}") String issuer,
            @Value("${STREETPROOF_AUDIENCE:}") String audience,
            @Value("${STREETPROOF_JWKS:}") String jwks,
            @Value("${STREETPROOF_DEMO_ORIGIN:}") String demoOrigin,
            @Value("${STREETPROOF_SECURE_COOKIE:true}") boolean secureCookie) {
        if (!Set.of("demo", "pilot").contains(mode) || !Set.of("private", "public", "local").contains(surface)
                || (mode.equals("pilot") && surface.equals("local"))) {
            throw new IllegalArgumentException("Invalid operating profile");
        }
        JwtDecoder tokens = mode.equals("pilot") ? decoder(issuer, audience, jwks) : null;
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                    FilterChain chain) throws IOException, ServletException {
                String requestId = id();
                request.setAttribute("requestId", requestId);
                response.setHeader("X-Request-Id", requestId);
                response.setHeader("Cache-Control", "no-store");
                String path = request.getRequestURI().substring(request.getContextPath().length());
                boolean ticketRoute = path.equals("/api/tickets") || path.startsWith("/api/tickets/");
                boolean publicRoute = ticketRoute || path.startsWith("/api/petitions") || path.startsWith("/api/my/");
                boolean safe = Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod());
                try {
                    if (path.startsWith("/api/")) {
                        boolean sharedDemo = tokens == null && surface.equals("local");
                        if (ticketRoute && tokens == null && !sharedDemo) throw missing();
                        if ((!publicRoute && surface.equals("public")) || (publicRoute && surface.equals("private"))) {
                            throw missing();
                        }
                        if (tokens == null) {
                            if (!safe && "cross-site".equals(request.getHeader("Sec-Fetch-Site"))) throw new Fault(403, "origin_denied");
                            String origin = request.getHeader("Origin");
                            String serverOrigin = request.getScheme() + "://" + request.getServerName()
                                    + (request.getServerPort() == 80 || request.getServerPort() == 443 ? "" : ":" + request.getServerPort());
                            if (!safe && origin != null && !origin.equals(serverOrigin) && !origin.equals(demoOrigin)) {
                                throw new Fault(403, "origin_denied");
                            }
                            String subject = demoSession(store, request, response, secureCookie);
                            request.setAttribute("sharedDemo", sharedDemo);
                            request.setAttribute("actor", new Actor("demo:" + subject, "berlin", subject,
                                    publicRoute ? "resident" : "admin", true));
                        } else {
                            String header = request.getHeader("Authorization");
                            if (header == null && publicRoute && safe && !path.startsWith("/api/my/")) {
                                chain.doFilter(request, response);
                                return;
                            }
                            if (header == null || !header.startsWith("Bearer ")) throw new Fault(401, "authentication_required");
                            Jwt jwt;
                            try { jwt = tokens.decode(header.substring(7)); }
                            catch (org.springframework.security.oauth2.jwt.JwtException e) { throw new Fault(401, "invalid_token"); }
                            String role = jwt.getClaimAsString("streetproof_role");
                            String tenant = jwt.getClaimAsString("streetproof_tenant");
                            String subject = jwt.getSubject();
                            if (subject == null || tenant == null || !tenant.matches("[a-z0-9-]{1,60}")
                                    || role == null || (publicRoute ? !role.equals("resident")
                                    : !Set.of("admin", "inspector", "moderator", "reviewer", "rate-admin").contains(role))) {
                                throw new Fault(403, "forbidden");
                            }
                            request.setAttribute("actor", new Actor("pilot:" + tenant, tenant, subject, role, false));
                        }
                    }
                    chain.doFilter(request, response);
                } catch (Fault error) {
                    response.setStatus(error.status);
                    response.setContentType("application/json");
                    json.writeValue(response.getOutputStream(), data("code", error.code, "message", error.code,
                            "fields", java.util.List.of(), "requestId", requestId));
                }
            }
        };
    }

    private String demoSession(Store store, HttpServletRequest request, HttpServletResponse response, boolean secure) {
        String cookie = request.getCookies() == null ? "" : Arrays.stream(request.getCookies())
                .filter(item -> item.getName().equals("sp-demo")).map(jakarta.servlet.http.Cookie::getValue)
                .findFirst().orElse("");
        if (cookie.matches("[a-zA-Z0-9_\\-]{43}")) {
            var record = store.transact(tx -> tx.get("demo-auth", "session", cookie));
            if (!record.isEmpty() && Instant.parse(value(record, "expiresAt")).isAfter(Instant.now())) return cookie;
        }
        byte[] random = new byte[32];
        new java.security.SecureRandom().nextBytes(random);
        String session = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        Duration lifetime = Duration.ofMinutes(45);
        store.transact(tx -> {
            tx.put("demo-auth", "session", session, data("expiresAt", Instant.now().plus(lifetime).toString()));
            return null;
        });
        response.addHeader("Set-Cookie", ResponseCookie.from("sp-demo", session).httpOnly(true)
                .secure(secure).sameSite("Lax").maxAge(lifetime).path("/").build().toString());
        return session;
    }

    private JwtDecoder decoder(String issuer, String audience, String jwks) {
        if (!issuer.startsWith("https://") || audience.isBlank() || !jwks.startsWith("https://")) {
            throw new IllegalArgumentException("Pilot requires HTTPS OIDC issuer and JWKS, and a token audience");
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
        var issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        decoder.setJwtValidator(jwt -> {
            var validation = issuerValidator.validate(jwt);
            if (validation.hasErrors()) return validation;
            return jwt.getAudience().contains(audience) ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong audience", null));
        });
        return decoder;
    }

    static Actor actor(HttpServletRequest request) {
        if (request.getAttribute("actor") instanceof Actor actor) return actor;
        throw new Fault(401, "authentication_required");
    }

    record Actor(String scope, String district, String subject, String role, boolean demo) {
        void require(String... roles) {
            if (!role.equals("admin") && !Set.of(roles).contains(role)) throw new Fault(403, "forbidden");
        }
    }
}
