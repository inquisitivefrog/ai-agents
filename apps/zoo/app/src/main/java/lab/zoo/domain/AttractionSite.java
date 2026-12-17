package lab.zoo.domain;

import jakarta.persistence.*;

/**
 * An exhibit: one species, with a ticket-sensing station on the trail. Its area on the map is its
 * {@link AnimalType}; the map layout is computed by the renderer from the type and trail order.
 */
@Entity
@Table(name = "attraction_site")
public class AttractionSite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(nullable = false, length = 128)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "animal_type", nullable = false, length = 32)
    private AnimalType animalType;

    /** Position along the walking trail, starting from the entrance. */
    @Column(name = "trail_order", nullable = false)
    private int trailOrder;

    protected AttractionSite() {
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public AnimalType getAnimalType() { return animalType; }
    public int getTrailOrder() { return trailOrder; }
}
