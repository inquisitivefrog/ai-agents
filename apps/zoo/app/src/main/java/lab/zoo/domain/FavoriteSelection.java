package lab.zoo.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** A visitor picked an animal type as their favorite on the map. Append-only. */
@Entity
@Table(name = "favorite_selection")
public class FavoriteSelection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "animal_type", nullable = false, length = 32)
    private AnimalType animalType;

    @Column(name = "ticket_id", length = 36)
    private String ticketId;

    @Column(name = "selected_at", nullable = false)
    private Instant selectedAt;

    protected FavoriteSelection() {
    }

    public FavoriteSelection(AnimalType animalType, String ticketId) {
        this.animalType = animalType;
        this.ticketId = ticketId;
        this.selectedAt = Instant.now();
    }

    public Long getId() { return id; }
    public AnimalType getAnimalType() { return animalType; }
    public String getTicketId() { return ticketId; }
    public Instant getSelectedAt() { return selectedAt; }
}
