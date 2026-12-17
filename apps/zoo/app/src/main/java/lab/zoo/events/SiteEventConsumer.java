package lab.zoo.events;

import lab.zoo.config.ZooProperties;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * Consumes site events in batches and folds them into MySQL. Every Tomcat instance joins the
 * same consumer group, so partitions are spread across the webapp tier.
 */
@Configuration
@ConditionalOnProperty(name = "zoo.events.mode", havingValue = "kafka", matchIfMissing = true)
public class SiteEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(SiteEventConsumer.class);

    private final CounterService counters;
    private final JsonMapper json;

    public SiteEventConsumer(CounterService counters, JsonMapper json) {
        this.counters = counters;
        this.json = json;
    }

    @Bean
    NewTopic siteEventsTopic(ZooProperties props) {
        return TopicBuilder.name(props.events().topic()).partitions(props.events().partitions()).replicas(1).build();
    }

    @KafkaListener(topics = "${zoo.events.topic:zoo.site-events}", groupId = "zoo-counters", batch = "true")
    public void onEvents(List<String> payloads) {
        List<SiteEvent> events = new ArrayList<>(payloads.size());
        for (String p : payloads) {
            try {
                events.add(json.readValue(p, SiteEvent.class));
            } catch (RuntimeException ex) {
                log.error("dropping unparseable site event: {}", ex.toString());
            }
        }
        counters.apply(events);
    }
}
