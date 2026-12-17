package lab.zoo.events;

import lab.zoo.domain.Operation;
import lab.zoo.domain.SiteCounterRepository;
import lab.zoo.domain.Visit;
import lab.zoo.domain.VisitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Folds a batch of events into durable per-site counters and the visit log. */
@Service
public class CounterService {

    private final SiteCounterRepository counters;
    private final VisitRepository visits;

    public CounterService(SiteCounterRepository counters, VisitRepository visits) {
        this.counters = counters;
        this.visits = visits;
    }

    @Transactional
    public void apply(List<SiteEvent> events) {
        if (events.isEmpty()) {
            return;
        }
        // TreeMap => rows always updated in site-id order, so concurrent consumers can't deadlock.
        Map<Long, Map<Operation, Long>> perSite = new TreeMap<>();
        List<Visit> newVisits = new ArrayList<>();
        for (SiteEvent e : events) {
            perSite.computeIfAbsent(e.siteId(), k -> new EnumMap<>(Operation.class)).merge(e.op(), 1L, Long::sum);
            if (e.op() == Operation.READ && e.ticketId() != null) {
                newVisits.add(new Visit(e.ticketId(), e.siteId(), e.at()));
            }
        }
        perSite.forEach((siteId, ops) -> counters.increment(siteId,
                ops.getOrDefault(Operation.CREATE, 0L),
                ops.getOrDefault(Operation.READ, 0L),
                ops.getOrDefault(Operation.UPDATE, 0L),
                ops.getOrDefault(Operation.DELETE, 0L),
                ops.getOrDefault(Operation.SEARCH, 0L)));
        visits.saveAll(newVisits);
    }
}
