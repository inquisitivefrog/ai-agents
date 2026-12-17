package lab.zoo.service;

import lab.zoo.domain.AnimalType;
import lab.zoo.map.ZooMapRenderer;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Service
public class MapService {

    private final SiteCatalog catalog;
    private final ZooMapRenderer renderer;

    public MapService(SiteCatalog catalog, ZooMapRenderer renderer) {
        this.catalog = catalog;
        this.renderer = renderer;
    }

    @Cacheable(value = SiteCatalog.MAPS, key = "#favorite == null ? 'all' : #favorite.name()")
    public String svg(AnimalType favorite) {
        return renderer.render(catalog.all(), favorite);
    }
}
