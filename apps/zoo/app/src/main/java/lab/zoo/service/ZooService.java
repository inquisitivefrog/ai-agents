package lab.zoo.service;

import lab.zoo.config.ZooProperties;
import lab.zoo.domain.*;
import lab.zoo.events.SiteEvent;
import lab.zoo.events.SiteEventSink;
import lab.zoo.service.Views.AnimalView;
import lab.zoo.service.Views.CareView;
import lab.zoo.service.Views.SiteView;
import lab.zoo.service.ZooExceptions.Conflict;
import lab.zoo.service.ZooExceptions.NotFound;
import lab.zoo.service.ZooExceptions.TicketRejected;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Attraction-site operations. Each counted operation commits its own MySQL change first and only then
 * emits a {@link SiteEvent}, so a rolled-back change is never counted.
 */
@Service
public class ZooService {

    public record VisitResult(SiteView site, AnimalView animal, ImageService.Image image) {
    }

    public record NewAnimal(String name, String species, AnimalType animalType, String imageName) {
    }

    public record AnimalChanges(String name, String species, String imageName) {
    }

    public record CareRequest(Long animalId, CareType type, String keeper, String notes) {
    }

    private final AttractionSiteRepository sites;
    private final AnimalRepository animals;
    private final TicketRepository tickets;
    private final CareEventRepository care;
    private final FavoriteSelectionRepository favorites;
    private final SiteCatalog catalog;
    private final MapService maps;
    private final ImageService images;
    private final SiteEventSink sink;
    private final OperationMetrics metrics;
    private final RealtimeLeaderboard leaderboard;
    private final TransactionTemplate tx;
    private final ZoneId zone;

    public ZooService(AttractionSiteRepository sites, AnimalRepository animals, TicketRepository tickets,
                      CareEventRepository care, FavoriteSelectionRepository favorites, SiteCatalog catalog, MapService maps, ImageService images,
                      SiteEventSink sink, OperationMetrics metrics, RealtimeLeaderboard leaderboard,
                      TransactionTemplate tx, ZooProperties props) {
        this.sites = sites;
        this.animals = animals;
        this.tickets = tickets;
        this.care = care;
        this.favorites = favorites;
        this.catalog = catalog;
        this.maps = maps;
        this.images = images;
        this.sink = sink;
        this.metrics = metrics;
        this.leaderboard = leaderboard;
        this.tx = tx;
        this.zone = ZoneId.of(props.timezone());
    }

    public List<SiteView> listSites() {
        return catalog.all();
    }

    public SiteView site(String code) {
        return catalog.byCode(catalog.all(), code).orElseThrow(() -> new NotFound("no attraction site " + code));
    }

    /** READ: a ticket was sensed at the site's station. Returns an image of one of the site's animals. */
    public VisitResult visit(String code, String ticketId) {
        SiteView site = site(code);
        if (ticketId == null || ticketId.isBlank()) {
            metrics.visitRejected("missing");
            throw new TicketRejected("a ticket is required to visit " + code);
        }
        Ticket ticket = tickets.findById(ticketId).orElse(null);
        if (ticket == null) {
            metrics.visitRejected("unknown");
            throw new TicketRejected("unknown ticket " + ticketId);
        }
        if (!ticket.getValidOn().equals(LocalDate.now(zone))) {
            metrics.visitRejected("expired");
            throw new TicketRejected("ticket " + ticketId + " was valid on " + ticket.getValidOn());
        }
        AnimalView animal = site.animals().isEmpty() ? null
                : site.animals().get(ThreadLocalRandom.current().nextInt(site.animals().size()));
        ImageService.Image image = animal == null
                ? images.placeholder(site.name() + " (habitat empty)")
                : images.animal(site.animalType(), animal.imageName(), animal.species());
        count(site, Operation.READ, ticketId);
        leaderboard.visited(site.code(), site.animalType());
        return new VisitResult(site, animal, image);
    }

    /**
     * CREATE: zookeepers bought a new animal for the exhibit. An exhibit holds one species, so species and
     * image default to the exhibit's, and a different type or species is a conflict.
     */
    public AnimalView buyAnimal(String code, NewAnimal req) {
        SiteView view = site(code);
        AnimalView created = tx.execute(status -> {
            AttractionSite site = siteEntity(code);
            if (req.animalType() != null && req.animalType() != site.getAnimalType()) {
                throw new Conflict(site.getName() + " is in the " + site.getAnimalType() + " area, not " + req.animalType());
            }
            if (req.species() != null && !req.species().equalsIgnoreCase(site.getName())) {
                throw new Conflict("the " + site.getName() + " exhibit can't house a " + req.species());
            }
            String image = req.imageName() != null ? req.imageName()
                    : view.animals().isEmpty() ? code.replace('-', '_') : view.animals().getFirst().imageName();
            return AnimalView.of(animals.save(new Animal(site, req.name(), site.getName(), image)));
        });
        catalog.evict();
        count(view, Operation.CREATE, null);
        return created;
    }

    /** UPDATE: an animal's record was edited. */
    public AnimalView updateAnimal(String code, long animalId, AnimalChanges changes) {
        SiteView site = site(code);
        long siteId = site.id();
        AnimalView updated = tx.execute(status -> {
            Animal a = activeAnimal(siteId, code, animalId);
            a.update(changes.name(), changes.species(), changes.imageName());
            return AnimalView.of(a);
        });
        catalog.evict();
        count(site, Operation.UPDATE, null);
        return updated;
    }

    /** UPDATE: feeding, shots or a waste sample. */
    public CareView care(String code, CareRequest req) {
        SiteView site = site(code);
        long siteId = site.id();
        CareView saved = tx.execute(status -> {
            if (req.animalId() != null) {
                activeAnimal(siteId, code, req.animalId());
            }
            return CareView.of(care.save(new CareEvent(siteId, req.animalId(), req.type(), req.keeper(), req.notes())));
        });
        count(site, Operation.UPDATE, null);
        return saved;
    }

    public List<CareView> recentCare(String code, int limit) {
        long siteId = siteEntity(code).getId();
        return care.findBySiteIdOrderByPerformedAtDesc(siteId, PageRequest.of(0, Math.clamp(limit, 1, 200)))
                .stream().map(CareView::of).toList();
    }

    /** DELETE: zookeepers sold an animal. The record is kept (inactive) for history. */
    public void sellAnimal(String code, long animalId) {
        SiteView site = site(code);
        tx.executeWithoutResult(status -> activeAnimal(site.id(), code, animalId).sell());
        catalog.evict();
        count(site, Operation.DELETE, null);
    }

    /** SEARCH: exhibits of the given animal type (its map area). Each one gets SEARCH++. */
    public List<SiteView> search(AnimalType type) {
        List<SiteView> hits = catalog.all().stream().filter(s -> s.animalType() == type).toList();
        hits.forEach(s -> count(s, Operation.SEARCH, null));
        return hits;
    }

    /**
     * The visitor map. With a favorite type, its area is highlighted, each of its exhibits gets SEARCH++,
     * and the pick is recorded once (favorite_selection, zoo_favorite_selections_total) so animal-type
     * demand can be compared. With a ticket, the favorite is also remembered on the ticket.
     */
    public String map(AnimalType favorite, String ticketId) {
        if (favorite != null) {
            String ticket = ticketId == null || ticketId.isBlank() ? null : ticketId;
            tx.executeWithoutResult(status -> {
                if (ticket != null) {
                    tickets.findById(ticket).ifPresent(t -> t.setFavoriteType(favorite));
                }
                favorites.save(new FavoriteSelection(favorite, ticket));
            });
            metrics.favoriteSelected(favorite);
            search(favorite);
        }
        return maps.svg(favorite);
    }

    public ImageService.Image animalImage(long animalId) {
        return tx.execute(status -> {
            Animal a = animals.findById(animalId).orElseThrow(() -> new NotFound("no animal " + animalId));
            return images.animal(a.getSite().getAnimalType(), a.getImageName(), a.getSpecies());
        });
    }

    public ImageService.Image typeImage(AnimalType type) {
        return images.group(type);
    }

    private void count(SiteView site, Operation op, String ticketId) {
        metrics.operation(site.code(), site.animalType(), op);
        sink.publish(SiteEvent.of(site.id(), site.code(), op, ticketId));
    }

    private AttractionSite siteEntity(String code) {
        return sites.findByCode(code).orElseThrow(() -> new NotFound("no attraction site " + code));
    }

    private Animal activeAnimal(long siteId, String code, long animalId) {
        Animal a = animals.findByIdAndSiteId(animalId, siteId)
                .orElseThrow(() -> new NotFound("no animal " + animalId + " at " + code));
        if (!a.isActive()) {
            throw new NotFound("animal " + animalId + " was sold");
        }
        return a;
    }
}
