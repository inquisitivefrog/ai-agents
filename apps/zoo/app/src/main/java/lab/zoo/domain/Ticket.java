package lab.zoo.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "ticket")
public class Ticket {

    @Id
    @Column(length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "ticket_type", nullable = false, length = 16)
    private TicketType type;

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    @Column(name = "purchased_at", nullable = false)
    private Instant purchasedAt;

    @Column(name = "valid_on", nullable = false)
    private LocalDate validOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "favorite_type", length = 32)
    private AnimalType favoriteType;

    protected Ticket() {
    }

    public Ticket(String id, TicketType type, LocalDate validOn) {
        this.id = id;
        this.type = type;
        this.priceCents = type.priceCents();
        this.purchasedAt = Instant.now();
        this.validOn = validOn;
    }

    public void setFavoriteType(AnimalType favoriteType) {
        this.favoriteType = favoriteType;
    }

    public String getId() { return id; }
    public TicketType getType() { return type; }
    public int getPriceCents() { return priceCents; }
    public Instant getPurchasedAt() { return purchasedAt; }
    public LocalDate getValidOn() { return validOn; }
    public AnimalType getFavoriteType() { return favoriteType; }
}
