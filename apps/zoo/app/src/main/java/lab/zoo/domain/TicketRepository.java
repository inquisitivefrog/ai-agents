package lab.zoo.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, String> {

    @Query("select t.type, count(t), sum(t.priceCents) from Ticket t where t.validOn = :day group by t.type")
    List<Object[]> salesByType(@Param("day") LocalDate day);
}
