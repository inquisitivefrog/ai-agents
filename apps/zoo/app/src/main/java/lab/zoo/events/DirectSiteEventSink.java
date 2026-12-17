package lab.zoo.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/** zoo.events.mode=direct: apply counters synchronously. Used for local runs and tests (no Kafka). */
@Component
@ConditionalOnProperty(name = "zoo.events.mode", havingValue = "direct")
public class DirectSiteEventSink implements SiteEventSink {

    private final CounterService counters;

    public DirectSiteEventSink(CounterService counters) {
        this.counters = counters;
    }

    @Override
    public void publish(SiteEvent event) {
        counters.apply(List.of(event));
    }
}
