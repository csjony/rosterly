package com.rosterly.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ShiftRepository extends JpaRepository<Shift, Long> {

    @Query("""
            select s from Shift s left join fetch s.employee
            where s.team.id = :teamId and s.startsAt < :to and s.endsAt > :from
            order by s.startsAt, s.id""")
    List<Shift> findForTeam(Long teamId, Instant from, Instant to);

    @Query("""
            select s from Shift s
            where s.employee.id = :employeeId and s.startsAt < :to and s.endsAt > :from
            order by s.startsAt""")
    List<Shift> findForEmployee(Long employeeId, Instant from, Instant to);
}
