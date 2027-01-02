package com.rosterly.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    @Query("select e from Employee e join fetch e.team where lower(e.email) = lower(:email)")
    Optional<Employee> findByEmailIgnoreCase(String email);

    @Query("select e from Employee e join fetch e.team where e.entraObjectId = :objectId")
    Optional<Employee> findByEntraObjectId(String objectId);

    List<Employee> findByTeamIdAndActiveTrueOrderByName(Long teamId);

    /**
     * Locks the employee row for the rest of the transaction. Every change to one person's
     * schedule takes this lock first, so two managers can't book overlapping shifts at once.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Employee e where e.id = :id")
    Optional<Employee> lockById(Long id);
}
