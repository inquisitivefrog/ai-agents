package lab.zoo.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** One ticket sensed at one station. Written by the event consumer, not the request thread. */
@Entity
@Table(name = "visit")
public class Visit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false, length = 36)
    private String ticketId;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "visited_at", nullable = false)
    private Instant visitedAt;

    protected Visit() {
    }

    public Visit(String ticketId, Long siteId, Instant visitedAt) {
        this.ticketId = ticketId;
        this.siteId = siteId;
        this.visitedAt = visitedAt;
    }

    public Long getId() { return id; }
    public String getTicketId() { return ticketId; }
    public Long getSiteId() { return siteId; }
    public Instant getVisitedAt() { return visitedAt; }
}
