package lab.zoo.service;

import lab.zoo.config.ZooProperties;
import lab.zoo.domain.*;
import lab.zoo.service.Views.*;
import lab.zoo.service.ZooExceptions.NotFound;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TicketService {

    private final TicketRepository tickets;
    private final VisitRepository visits;
    private final SiteCatalog catalog;
    private final OperationMetrics metrics;
    private final ZoneId zone;

    public TicketService(TicketRepository tickets, VisitRepository visits, SiteCatalog catalog,
                         OperationMetrics metrics, ZooProperties props) {
        this.tickets = tickets;
        this.visits = visits;
        this.catalog = catalog;
        this.metrics = metrics;
        this.zone = ZoneId.of(props.timezone());
    }

    @Transactional
    public TicketView buy(TicketType type) {
        Ticket t = tickets.save(new Ticket(UUID.randomUUID().toString(), type, LocalDate.now(zone)));
        metrics.ticketSold(type);
        return TicketView.of(t);
    }

    @Transactional(readOnly = true)
    public TicketDetail get(String id) {
        Ticket t = tickets.findById(id).orElseThrow(() -> new NotFound("no ticket " + id));
        Map<Long, String> codes = catalog.all().stream().collect(Collectors.toMap(SiteView::id, SiteView::code));
        List<VisitView> v = visits.findByTicketIdOrderByVisitedAtAsc(id).stream()
                .map(x -> new VisitView(codes.getOrDefault(x.getSiteId(), "site-" + x.getSiteId()), x.getVisitedAt()))
                .toList();
        return new TicketDetail(TicketView.of(t), v);
    }

    /** Visitation for one day: tickets sold by type and how many sites ticket holders visited. */
    @Transactional(readOnly = true)
    public Visitation visitation(LocalDate day) {
        List<SalesLine> sales = tickets.salesByType(day).stream()
                .map(r -> new SalesLine((TicketType) r[0], ((Number) r[1]).longValue(), ((Number) r[2]).longValue()))
                .toList();
        long sold = sales.stream().mapToLong(SalesLine::sold).sum();
        Object[] totals = visits.visitTotals(day.atStartOfDay(zone).toInstant(),
                day.plusDays(1).atStartOfDay(zone).toInstant()).getFirst();
        long visitCount = ((Number) totals[0]).longValue();
        long visitingTickets = ((Number) totals[1]).longValue();
        double avg = visitingTickets == 0 ? 0 : Math.round(100.0 * visitCount / visitingTickets) / 100.0;
        return new Visitation(day, sales, sold, visitCount, visitingTickets, avg);
    }

    public LocalDate today() {
        return LocalDate.now(zone);
    }
}
