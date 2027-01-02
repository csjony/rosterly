package com.rosterly.service;

import com.rosterly.domain.Employee;
import com.rosterly.domain.EmployeeRepository;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ties a Microsoft Entra ID account to an employee. The first sign-in is matched by the account's
 * sign-in name; from then on only the account's object id counts, so renaming an account, or giving a
 * leaver's address to someone new, never opens another person's roster.
 */
@Component
public class AccountLink {
    private final EmployeeRepository employees;
    private final JdbcTemplate db;

    public AccountLink(EmployeeRepository employees, JdbcTemplate db) {
        this.employees = employees;
        this.db = db;
    }

    /** Runs in its own transaction: the request asking who this is may be read-only. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<Employee> firstSignIn(String objectId, String signInName) {
        int linked = db.update("""
                UPDATE employees SET entra_object_id = ?
                WHERE lower(email) = lower(?) AND entra_object_id IS NULL AND active""", objectId, signInName);
        return linked == 1 ? employees.findByEntraObjectId(objectId) : Optional.empty();
    }
}
