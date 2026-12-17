package lab.zoo.web;

import lab.zoo.domain.AnimalType;
import lab.zoo.service.ImageService;
import lab.zoo.service.Views.AnimalTypeView;
import lab.zoo.service.ZooService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api")
public class MapController {

    private static final MediaType SVG = MediaType.parseMediaType("image/svg+xml");

    private final ZooService zoo;

    public MapController(ZooService zoo) {
        this.zoo = zoo;
    }

    /**
     * Zoo map (SVG). {@code favorite} highlights that type's area, counts a SEARCH for each of its exhibits
     * and records one favorite selection;
     * {@code ticket} remembers the favorite on the visitor's ticket.
     */
    @GetMapping("/map")
    public ResponseEntity<String> map(@RequestParam(required = false) AnimalType favorite,
                                      @RequestParam(required = false) String ticket) {
        return ResponseEntity.ok().contentType(SVG).cacheControl(CacheControl.noStore()).body(zoo.map(favorite, ticket));
    }

    @GetMapping("/animal-types")
    public List<AnimalTypeView> animalTypes() {
        return Arrays.stream(AnimalType.values())
                .map(t -> new AnimalTypeView(t, t.label(), t.color(), "api/animal-types/" + t.name() + "/image"))
                .toList();
    }

    /** Group image of an animal type (not counted). */
    @GetMapping("/animal-types/{type}/image")
    public ResponseEntity<byte[]> typeImage(@PathVariable AnimalType type) {
        ImageService.Image img = zoo.typeImage(type);
        return ResponseEntity.ok().contentType(img.mediaType()).cacheControl(CacheControl.noCache()).body(img.bytes());
    }
}
