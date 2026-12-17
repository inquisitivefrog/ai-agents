package lab.zoo.events;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lab.zoo.config.ZooProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * zoo.events.mode=kafka (default): publish asynchronously. A publish failure is logged and counted
 * (zoo_events_publish_failures_total) but never fails the visitor's request.
 */
@Component
@ConditionalOnProperty(name = "zoo.events.mode", havingValue = "kafka", matchIfMissing = true)
public class KafkaSiteEventSink implements SiteEventSink {

    private static final Logger log = LoggerFactory.getLogger(KafkaSiteEventSink.class);

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String topic;
    private final Counter failures;

    public KafkaSiteEventSink(KafkaTemplate<String, String> kafka, JsonMapper json,
                              ZooProperties props, MeterRegistry registry) {
        this.kafka = kafka;
        this.json = json;
        this.topic = props.events().topic();
        this.failures = Counter.builder("zoo.events.publish.failures")
                .description("Site events that could not be handed to Kafka")
                .register(registry);
    }

    @Override
    public void publish(SiteEvent event) {
        try {
            kafka.send(topic, event.siteCode(), json.writeValueAsString(event))
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            failures.increment();
                            log.error("kafka publish failed site={} op={} eventId={}: {}",
                                    event.siteCode(), event.op(), event.eventId(), ex.toString());
                        }
                    });
        } catch (RuntimeException ex) {
            // metadata unavailable within max.block.ms, serializer error, ...
            failures.increment();
            log.error("kafka publish failed site={} op={} eventId={}: {}",
                    event.siteCode(), event.op(), event.eventId(), ex.toString());
        }
    }
}
