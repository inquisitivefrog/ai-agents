package lab.zoo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * All zoo-specific settings, bound from {@code zoo.*}.
 *
 * @param imagesDir   image root: {@code group/zoo_<type>.jpeg} and {@code individual/<type>/zoo_<image>.jpeg}
 * @param events      event pipeline settings
 * @param valkey      Valkey (cache + realtime leaderboard) settings
 * @param timezone    zone used to decide which day a ticket is valid on
 */
@ConfigurationProperties(prefix = "zoo")
public record ZooProperties(
        @DefaultValue("/opt/zoo/images") String imagesDir,
        @DefaultValue Events events,
        @DefaultValue Valkey valkey,
        @DefaultValue("America/Los_Angeles") String timezone) {

    /**
     * @param mode  {@code kafka} (deployed) or {@code direct} (local runs/tests: counters applied in-request)
     * @param topic Kafka topic carrying site events
     */
    public record Events(@DefaultValue("kafka") String mode,
                         @DefaultValue("zoo.site-events") String topic,
                         @DefaultValue("3") int partitions) {
    }

    /** @param enabled when false the Valkey leaderboard is skipped and stats fall back to MySQL */
    public record Valkey(@DefaultValue("true") boolean enabled) {
    }
}
