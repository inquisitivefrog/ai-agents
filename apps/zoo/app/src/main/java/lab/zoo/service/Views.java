package lab.zoo.service;

import lab.zoo.domain.*;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** API/view records. Serializable because some are cached in Valkey. */
public final class Views {

    private Views() {
    }

    public record AnimalView(long id, String name, String species, String imageName, String imageUrl,
                             Instant acquiredAt) implements Serializable {
        public static AnimalView of(Animal a) {
            return new AnimalView(a.getId(), a.getName(), a.getSpecies(), a.getImageName(),
                    "api/animals/" + a.getId() + "/image", a.getAcquiredAt());
        }
    }

    public record SiteView(long id, String code, String name, AnimalType animalType, int trailOrder,
                           List<AnimalView> animals) implements Serializable {
        public static SiteView of(AttractionSite s, List<AnimalView> animals) {
            return new SiteView(s.getId(), s.getCode(), s.getName(), s.getAnimalType(), s.getTrailOrder(), animals);
        }
    }

    public record TicketView(String id, TicketType type, int priceCents, Instant purchasedAt, LocalDate validOn,
                             AnimalType favoriteType) {
        public static TicketView of(Ticket t) {
            return new TicketView(t.getId(), t.getType(), t.getPriceCents(), t.getPurchasedAt(), t.getValidOn(),
                    t.getFavoriteType());
        }
    }

    public record VisitView(String siteCode, Instant visitedAt) {
    }

    public record TicketDetail(TicketView ticket, List<VisitView> visits) {
    }

    public record CareView(long id, Long animalId, CareType type, String keeper, String notes, Instant performedAt) {
        public static CareView of(CareEvent c) {
            return new CareView(c.getId(), c.getAnimalId(), c.getType(), c.getKeeper(), c.getNotes(),
                    c.getPerformedAt());
        }
    }

    public record SiteCounts(String code, String name, AnimalType animalType, long create, long read, long update,
                             long delete, long search) {
    }

    public record Popularity(String code, String name, long visits, String source) {
    }

    public record SalesLine(TicketType type, long sold, long revenueCents) {
    }

    public record Visitation(LocalDate day, List<SalesLine> sales, long ticketsSold, long visits,
                             long ticketsThatVisited, double avgSitesPerVisitingTicket) {
    }

    public record AnimalTypeView(AnimalType type, String label, String color, String imageUrl) {
    }

    /**
     * Popularity of one animal type (map area). {@code visitsPerExhibit} normalizes for areas with more
     * exhibits; {@code favoriteSelections} counts visitors who picked the type on the map. Together they
     * show which types to add more of.
     */
    public record TypeStats(AnimalType type, String label, int exhibits, int animals, long visits,
                            double visitsPerExhibit, double visitShare, long favoriteSelections,
                            double favoriteShare, long create, long update, long delete, long search,
                            String topExhibit) {
    }
}
