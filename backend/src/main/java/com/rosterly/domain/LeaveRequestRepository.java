package com.rosterly.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    @Query("""
            select l from LeaveRequest l
            where l.employee.id = :employeeId and l.status in :statuses
              and l.firstDay <= :last and l.lastDay >= :first""")
    List<LeaveRequest> findOverlapping(Long employeeId, Collection<LeaveStatus> statuses, LocalDate first, LocalDate last);

    @Query("""
            select l from LeaveRequest l join fetch l.employee e
            where e.team.id = :teamId and l.status in :statuses
              and l.firstDay <= :last and l.lastDay >= :first
            order by l.firstDay""")
    List<LeaveRequest> findForTeam(Long teamId, Collection<LeaveStatus> statuses, LocalDate first, LocalDate last);

    @Query("""
            select l from LeaveRequest l join fetch l.employee e
            where e.team.id = :teamId and l.status = :status order by l.firstDay""")
    List<LeaveRequest> findByTeamAndStatus(Long teamId, LeaveStatus status);

    List<LeaveRequest> findByEmployeeIdOrderByFirstDayDesc(Long employeeId);

    @Query("select l from LeaveRequest l join fetch l.employee e join fetch e.team where l.id = :id")
    Optional<LeaveRequest> findWithEmployee(Long id);
}
