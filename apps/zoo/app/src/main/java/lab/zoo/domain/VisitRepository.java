package lab.zoo.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface VisitRepository extends JpaRepository<Visit, Long> {
    List<Visit> findByTicketIdOrderByVisitedAtAsc(String ticketId);

    @Query("select count(v), count(distinct v.ticketId) from Visit v where v.visitedAt >= :from and v.visitedAt < :to")
    List<Object[]> visitTotals(@Param("from") Instant from, @Param("to") Instant to);
}
