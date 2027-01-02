package com.rosterly.service;

import com.rosterly.domain.Employee;
import com.rosterly.domain.EmployeeRepository;
import com.rosterly.security.SecurityConfig;
import java.util.Optional;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Maps the signed-in identity to an active employee. With Entra ID the account's object id decides;
 * the token's "email" claim is never used, because people can edit it. The local and demo sign-in,
 * which this app issues itself, names the employee by e-mail.
 */
@Component
public class CurrentUser {
    private final EmployeeRepository employees;
    private final AccountLink accounts;

    public CurrentUser(EmployeeRepository employees, AccountLink accounts) {
        this.employees = employees;
        this.accounts = accounts;
    }

    public Employee get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw ApiException.forbidden("not signed in");
        }
        return employee(jwt)
                .filter(Employee::isActive)
                .orElseThrow(() -> ApiException.forbidden("no active employee for this account"));
    }

    private Optional<Employee> employee(Jwt jwt) {
        if (SecurityConfig.LOCAL_ISSUER.equals(jwt.getClaimAsString("iss"))) {
            return employees.findByEmailIgnoreCase(jwt.getClaimAsString("email"));
        }
        String objectId = jwt.getClaimAsString("oid");
        if (objectId == null) {
            return Optional.empty();
        }
        String signInName = jwt.getClaimAsString("preferred_username");
        return employees.findByEntraObjectId(objectId)
                .or(() -> signInName == null ? Optional.empty() : accounts.firstSignIn(objectId, signInName));
    }

    public Employee managerOf(Long teamId) {
        Employee me = get();
        if (!me.isManager() || !me.getTeam().getId().equals(teamId)) {
            throw ApiException.forbidden("only this team's manager can do that");
        }
        return me;
    }

    public Employee memberOf(Long teamId) {
        Employee me = get();
        if (!me.getTeam().getId().equals(teamId)) {
            throw ApiException.forbidden("you are not on this team");
        }
        return me;
    }
}
