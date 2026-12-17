package lab.zoo.service;

import lab.zoo.domain.Animal;
import lab.zoo.domain.AnimalRepository;
import lab.zoo.domain.AttractionSiteRepository;
import lab.zoo.service.Views.AnimalView;
import lab.zoo.service.Views.SiteView;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Sites with their resident animals; cached (Valkey when deployed) and evicted on animal changes. */
@Component
public class SiteCatalog {

    public static final String SITES = "sites";
    public static final String MAPS = "maps";

    private final AttractionSiteRepository sites;
    private final AnimalRepository animals;

    public SiteCatalog(AttractionSiteRepository sites, AnimalRepository animals) {
        this.sites = sites;
        this.animals = animals;
    }

    @Cacheable(SITES)
    @Transactional(readOnly = true)
    public List<SiteView> all() {
        Map<Long, List<AnimalView>> bySite = animals.findByActiveTrueOrderByIdAsc().stream()
                .collect(Collectors.groupingBy(a -> a.getSite().getId(),
                        Collectors.mapping(AnimalView::of, Collectors.toList())));
        return sites.findAllByOrderByTrailOrderAsc().stream()
                .map(s -> SiteView.of(s, bySite.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    public Optional<SiteView> byCode(List<SiteView> all, String code) {
        return all.stream().filter(s -> s.code().equals(code)).findFirst();
    }

    @CacheEvict(value = {SITES, MAPS}, allEntries = true)
    public void evict() {
        // annotation does the work
    }

    /** Convenience for callers holding an entity. */
    public static AnimalView view(Animal a) {
        return AnimalView.of(a);
    }
}
