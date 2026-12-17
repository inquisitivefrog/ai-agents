package lab.zoo.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "care_event")
public class CareEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "site_id", nullable = false)
    private Long siteId;

    @Column(name = "animal_id")
    private Long animalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "care_type", nullable = false, length = 32)
    private CareType type;

    @Column(nullable = false, length = 64)
    private String keeper;

    @Column(length = 512)
    private String notes;

    @Column(name = "performed_at", nullable = false)
    private Instant performedAt;

    protected CareEvent() {
    }

    public CareEvent(Long siteId, Long animalId, CareType type, String keeper, String notes) {
        this.siteId = siteId;
        this.animalId = animalId;
        this.type = type;
        this.keeper = keeper;
        this.notes = notes;
        this.performedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getSiteId() { return siteId; }
    public Long getAnimalId() { return animalId; }
    public CareType getType() { return type; }
    public String getKeeper() { return keeper; }
    public String getNotes() { return notes; }
    public Instant getPerformedAt() { return performedAt; }
}
