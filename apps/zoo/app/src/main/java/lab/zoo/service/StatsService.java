package lab.zoo.service;

import lab.zoo.domain.AnimalType;
import lab.zoo.domain.FavoriteSelectionRepository;
import lab.zoo.domain.SiteCounter;
import lab.zoo.domain.SiteCounterRepository;
import lab.zoo.service.Views.Popularity;
import lab.zoo.service.Views.SiteCounts;
import lab.zoo.service.Views.SiteView;
import lab.zoo.service.Views.TypeStats;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class StatsService {

    private final SiteCounterRepository counters;
    private final SiteCatalog catalog;
    private final RealtimeLeaderboard leaderboard;
    private final FavoriteSelectionRepository favorites;

    public StatsService(SiteCounterRepository counters, SiteCatalog catalog, RealtimeLeaderboard leaderboard,
                        FavoriteSelectionRepository favorites) {
        this.counters = counters;
        this.favorites = favorites;
        this.catalog = catalog;
        this.leaderboard = leaderboard;
    }

    /** Durable CRUDS totals per site (eventually consistent: updated by the event consumer). */
    @Transactional(readOnly = true)
    public List<SiteCounts> siteCounts() {
        Map<Long, SiteCounter> byId = counters.findAll().stream()
                .collect(Collectors.toMap(SiteCounter::getSiteId, Function.identity()));
        return catalog.all().stream().map(s -> {
            SiteCounter c = byId.get(s.id());
            return c == null
                    ? new SiteCounts(s.code(), s.name(), s.animalType(), 0, 0, 0, 0, 0)
                    : new SiteCounts(s.code(), s.name(), s.animalType(), c.getCreateCount(), c.getReadCount(),
                    c.getUpdateCount(), c.getDeleteCount(), c.getSearchCount());
        }).toList();
    }

    /** Most-visited sites: live from Valkey, or from MySQL totals when Valkey is unavailable. */
    public List<Popularity> popularity(int limit) {
        Map<String, String> names = catalog.all().stream().collect(Collectors.toMap(SiteView::code, SiteView::name));
        return leaderboard.top(limit)
                .map(top -> top.entrySet().stream()
                        .map(e -> new Popularity(e.getKey(), names.getOrDefault(e.getKey(), e.getKey()), e.getValue(), "valkey"))
                        .toList())
                .orElseGet(() -> siteCounts().stream()
                        .sorted(Comparator.comparingLong(SiteCounts::read).reversed())
                        .limit(limit)
                        .map(c -> new Popularity(c.code(), c.name(), c.read(), "mysql"))
                        .toList());
    }

    /**
     * Popularity per animal type (map area), from the durable exhibit counters and favorite picks. Sorted by
     * visits per exhibit, so a small area with star animals isn't outranked just by having fewer exhibits.
     */
    @Transactional(readOnly = true)
    public List<TypeStats> typeStats() {
        List<SiteCounts> sites = siteCounts();
        Map<String, Integer> animalsPerSite = catalog.all().stream()
                .collect(Collectors.toMap(SiteView::code, s -> s.animals().size()));
        Map<AnimalType, Long> picks = new EnumMap<>(AnimalType.class);
        for (Object[] r : favorites.countByType()) {
            picks.put((AnimalType) r[0], ((Number) r[1]).longValue());
        }
        long totalVisits = sites.stream().mapToLong(SiteCounts::read).sum();
        long totalPicks = picks.values().stream().mapToLong(Long::longValue).sum();
        return Arrays.stream(AnimalType.values()).map(t -> {
            List<SiteCounts> mine = sites.stream().filter(c -> c.animalType() == t).toList();
            long visits = mine.stream().mapToLong(SiteCounts::read).sum();
            long picked = picks.getOrDefault(t, 0L);
            String top = mine.stream().filter(c -> c.read() > 0).max(Comparator.comparingLong(SiteCounts::read))
                    .map(SiteCounts::name).orElse(null);
            return new TypeStats(t, t.label(), mine.size(),
                    mine.stream().mapToInt(c -> animalsPerSite.getOrDefault(c.code(), 0)).sum(),
                    visits, round(mine.isEmpty() ? 0 : (double) visits / mine.size()),
                    round(totalVisits == 0 ? 0 : (double) visits / totalVisits),
                    picked, round(totalPicks == 0 ? 0 : (double) picked / totalPicks),
                    mine.stream().mapToLong(SiteCounts::create).sum(),
                    mine.stream().mapToLong(SiteCounts::update).sum(),
                    mine.stream().mapToLong(SiteCounts::delete).sum(),
                    mine.stream().mapToLong(SiteCounts::search).sum(), top);
        }).sorted(Comparator.comparingDouble(TypeStats::visitsPerExhibit).reversed()).toList();
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
