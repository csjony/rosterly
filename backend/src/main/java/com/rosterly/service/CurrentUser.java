package com.rosterly.service;

import com.rosterly.domain.Employee;
import com.rosterly.domain.EmployeeRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Maps the signed-in identity to an employee. The token's e-mail claim
 * (Entra ID puts it in preferred_username) must match an active employee.
 */
@Component
public class CurrentUser {
    private final EmployeeRepository employees;

    public CurrentUser(EmployeeRepository employees) {
        this.employees = employees;
    }

    public Employee get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw ApiException.forbidden("not signed in");
        }
        String email = jwt.getClaimAsString("email");
        if (email == null) {
            email = jwt.getClaimAsString("preferred_username");
        }
        if (email == null) {
            throw ApiException.forbidden("the token has no e-mail claim");
        }
        return employees.findByEmailIgnoreCase(email)
                .filter(Employee::isActive)
                .orElseThrow(() -> ApiException.forbidden("no active employee for this account"));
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
