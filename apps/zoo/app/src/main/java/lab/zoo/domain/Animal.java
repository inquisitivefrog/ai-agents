package lab.zoo.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** An animal living at an attraction site. Selling an animal marks it inactive (soft delete). */
@Entity
@Table(name = "animal")
public class Animal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "site_id")
    private AttractionSite site;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(nullable = false, length = 128)
    private String species;

    /** Image base name without the zoo_ prefix or extension (e.g. "polar_bear"); see ImageService. */
    @Column(name = "image_name", nullable = false, length = 64)
    private String imageName;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "acquired_at", nullable = false)
    private Instant acquiredAt;

    @Column(name = "sold_at")
    private Instant soldAt;

    protected Animal() {
    }

    public Animal(AttractionSite site, String name, String species, String imageName) {
        this.site = site;
        this.name = name;
        this.species = species;
        this.imageName = imageName;
        this.acquiredAt = Instant.now();
    }

    public void update(String name, String species, String imageName) {
        if (name != null) this.name = name;
        if (species != null) this.species = species;
        if (imageName != null) this.imageName = imageName;
    }

    public void sell() {
        this.active = false;
        this.soldAt = Instant.now();
    }

    public Long getId() { return id; }
    public AttractionSite getSite() { return site; }
    public String getName() { return name; }
    public String getSpecies() { return species; }
    public String getImageName() { return imageName; }
    public boolean isActive() { return active; }
    public Instant getAcquiredAt() { return acquiredAt; }
    public Instant getSoldAt() { return soldAt; }
}
