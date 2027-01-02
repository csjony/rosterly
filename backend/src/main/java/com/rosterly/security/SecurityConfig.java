package com.rosterly.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Bearer-token API. In Azure the tokens come from Microsoft Entra ID (issuer and audience
 * from configuration). Locally, with the dev profile, tokens are signed with a shared secret
 * so you can sign in as any demo user without a tenant.
 *
 * Who may do what is decided from the employees table (manager or not), not from token roles,
 * so access follows the roster even when the identity provider is not configured with app roles.
 */
@Configuration
public class SecurityConfig {

    /** Who signs the tokens of the local and demo sign-in. */
    public static final String LOCAL_ISSUER = "rosterly-dev";

    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .cors(cors -> { })
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/dev/token").permitAll()
                        .requestMatchers(HttpMethod.GET, "/dev/users").permitAll()
                        // The bundled web app (demo image only): its page, assets and runtime config.
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/config.json", "/favicon.ico", "/*.js",
                                "/*.css", "/media/**", "/today", "/week", "/coverage", "/leave", "/approvals", "/hours", "/activity",
                                "/sign-in")
                        .permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(jwt -> { }));
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder(
            @Value("${rosterly.auth.dev-secret:}") String devSecret,
            @Value("${rosterly.auth.issuer:}") String issuer,
            @Value("${rosterly.auth.audience:}") String audience) {
        if (!devSecret.isBlank()) {
            if (!issuer.isBlank()) {
                // One or the other: a deployment that trusts Entra ID must not also trust a shared secret.
                throw new IllegalStateException("rosterly.auth.dev-secret and rosterly.auth.issuer are both set");
            }
            NimbusJwtDecoder local = NimbusJwtDecoder.withSecretKey(devKey(devSecret)).macAlgorithm(MacAlgorithm.HS256).build();
            local.setJwtValidator(JwtValidators.createDefaultWithIssuer(LOCAL_ISSUER));
            return local;
        }
        if (issuer.isBlank() || audience.isBlank()) {
            throw new IllegalStateException("set rosterly.auth.issuer and rosterly.auth.audience (or the dev profile)");
        }
        // Resolved on first use, so the app starts even if the identity provider is slow.
        return new SupplierJwtDecoder(() -> {
            NimbusJwtDecoder decoder = JwtDecoders.fromIssuerLocation(issuer);
            OAuth2TokenValidator<Jwt> audienceCheck =
                    new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains(audience));
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                    JwtValidators.createDefaultWithIssuer(issuer), audienceCheck));
            return decoder;
        });
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${rosterly.cors.allowed-origins:}") List<String> origins) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "If-Match"));
        cors.setExposedHeaders(List.of("ETag"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }

    static SecretKey devKey(String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("rosterly.auth.dev-secret must be at least 32 bytes");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
