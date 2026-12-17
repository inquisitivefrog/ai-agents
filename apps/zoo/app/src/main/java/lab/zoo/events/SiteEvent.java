package lab.zoo.events;

import lab.zoo.domain.Operation;

import java.time.Instant;
import java.util.UUID;

/**
 * One counted CRUDS operation at one attraction site. Published to Kafka keyed by site code,
 * so all events for a site land on the same partition (ordered per site).
 *
 * @param ticketId only set for READ (station scan) events
 */
public record SiteEvent(String eventId, long siteId, String siteCode, Operation op, String ticketId, Instant at) {

    public static SiteEvent of(long siteId, String siteCode, Operation op, String ticketId) {
        return new SiteEvent(UUID.randomUUID().toString(), siteId, siteCode, op, ticketId, Instant.now());
    }
}
