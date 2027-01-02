package com.rosterly.security;

import com.rosterly.domain.EmployeeRepository;
import com.rosterly.service.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-in as one of the demo users. Exists only with the dev profile (local) and the demo
 * profile (the public demo, which holds made-up data only); never in a real deployment.
 */
@RestController
@Profile({"dev", "demo"})
public class DevTokenController {

    public record TokenRequest(String email) {}

    private final NimbusJwtEncoder encoder;
    private final EmployeeRepository employees;

    public DevTokenController(@Value("${rosterly.auth.dev-secret}") String secret, EmployeeRepository employees) {
        this.encoder = NimbusJwtEncoder.withSecretKey(SecurityConfig.devKey(secret)).build();
        this.employees = employees;
    }

    @GetMapping("/dev/users")
    public List<Map<String, Object>> users() {
        return employees.findAll().stream()
                .filter(e -> e.isActive())
                .sorted(java.util.Comparator.comparing((com.rosterly.domain.Employee e) -> e.getRole()).reversed()
                        .thenComparing(com.rosterly.domain.Employee::getPosition).thenComparing(com.rosterly.domain.Employee::getName))
                .map(e -> Map.<String, Object>of("email", e.getEmail(), "name", e.getName(), "role", e.getRole(), "position", e.getPosition()))
                .toList();
    }

    @PostMapping("/dev/token")
    public Map<String, String> token(@RequestBody TokenRequest req) {
        var employee = employees.findByEmailIgnoreCase(req.email())
                .orElseThrow(() -> ApiException.notFound("demo user"));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.LOCAL_ISSUER)
                .subject(employee.getId().toString())
                .claim("email", employee.getEmail())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofHours(8)))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return Map.of("token", encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
    }
}
