package lab.zoo.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lab.zoo.domain.AnimalType;
import lab.zoo.domain.Operation;
import lab.zoo.domain.TicketType;
import org.springframework.stereotype.Component;

/**
 * Request-time Prometheus counters (per Tomcat instance, real time). The durable totals live in
 * MySQL; comparing the two shows event-pipeline lag or loss.
 */
@Component
public class OperationMetrics {

    private final MeterRegistry registry;

    public OperationMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** zoo_site_operations_total{site,type,op}: per exhibit; sum by (type) for animal-type popularity. */
    public void operation(String siteCode, AnimalType type, Operation op) {
        Counter.builder("zoo.site.operations")
                .description("CRUDS operations per exhibit (attraction site)")
                .tag("site", siteCode)
                .tag("type", type.name().toLowerCase())
                .tag("op", op.name().toLowerCase())
                .register(registry)
                .increment();
    }

    /** zoo_favorite_selections_total{type}: a visitor picked this type on the map. */
    public void favoriteSelected(AnimalType type) {
        Counter.builder("zoo.favorite.selections")
                .description("Favorite animal type picked on the map")
                .tag("type", type.name().toLowerCase())
                .register(registry)
                .increment();
    }

    /** zoo_tickets_sold_total{type} */
    public void ticketSold(TicketType type) {
        Counter.builder("zoo.tickets.sold").tag("type", type.name().toLowerCase()).register(registry).increment();
    }

    /** zoo_visits_rejected_total{reason} */
    public void visitRejected(String reason) {
        Counter.builder("zoo.visits.rejected").tag("reason", reason).register(registry).increment();
    }
}
