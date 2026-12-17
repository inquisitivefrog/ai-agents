package lab.zoo.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lab.zoo.domain.AnimalType;
import lab.zoo.domain.CareType;
import lab.zoo.service.ImageService;
import lab.zoo.service.Views.AnimalView;
import lab.zoo.service.Views.CareView;
import lab.zoo.service.Views.SiteView;
import lab.zoo.service.ZooService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Attraction sites: the CRUDS surface counted per site. */
@RestController
@RequestMapping("/api")
public class SiteController {

    public record NewAnimalRequest(@NotBlank @Size(max = 64) String name,
                                   @Size(min = 1, max = 128) String species,
                                   AnimalType animalType,
                                   @Pattern(regexp = ImageService.NAME_PATTERN) String imageName) {
    }

    public record UpdateAnimalRequest(@Size(min = 1, max = 64) String name,
                                      @Size(min = 1, max = 128) String species,
                                      @Pattern(regexp = ImageService.NAME_PATTERN) String imageName) {
    }

    public record CareRequest(Long animalId, @NotNull CareType type, @NotBlank @Size(max = 64) String keeper,
                              @Size(max = 512) String notes) {
    }

    private final ZooService zoo;

    public SiteController(ZooService zoo) {
        this.zoo = zoo;
    }

    @GetMapping("/sites")
    public List<SiteView> sites() {
        return zoo.listSites();
    }

    /** Site details. Not counted: only station scans are READs. */
    @GetMapping("/sites/{code}")
    public SiteView site(@PathVariable String code) {
        return zoo.site(code);
    }

    /** READ - station scan. Returns the animal image; X-Zoo-* headers describe what was seen. */
    @GetMapping("/sites/{code}/visit")
    public ResponseEntity<byte[]> visit(@PathVariable String code,
                                        @RequestParam(name = "ticket", required = false) String ticket) {
        ZooService.VisitResult r = zoo.visit(code, ticket);
        var resp = ResponseEntity.ok()
                .contentType(r.image().mediaType())
                .cacheControl(CacheControl.noStore())
                .header("X-Zoo-Site", r.site().code())
                .header("X-Zoo-Animal-Type", r.site().animalType().name());
        if (r.animal() != null) {
            resp.header("X-Zoo-Animal-Id", String.valueOf(r.animal().id()))
                    .header("X-Zoo-Animal", r.animal().species())
                    .header("X-Zoo-Animal-Name", r.animal().name());
        }
        if (r.image().placeholder()) {
            resp.header("X-Zoo-Image-Placeholder", "true");
        }
        return resp.body(r.image().bytes());
    }

    /** CREATE - buy an animal. */
    @PostMapping("/sites/{code}/animals")
    @ResponseStatus(HttpStatus.CREATED)
    public AnimalView buy(@PathVariable String code, @Valid @RequestBody NewAnimalRequest req) {
        return zoo.buyAnimal(code, new ZooService.NewAnimal(req.name(), req.species(), req.animalType(), req.imageName()));
    }

    /** UPDATE - edit an animal's record. */
    @PutMapping("/sites/{code}/animals/{animalId}")
    public AnimalView update(@PathVariable String code, @PathVariable long animalId,
                             @Valid @RequestBody UpdateAnimalRequest req) {
        return zoo.updateAnimal(code, animalId, new ZooService.AnimalChanges(req.name(), req.species(), req.imageName()));
    }

    /** UPDATE - record feeding, shots or a waste sample. */
    @PostMapping("/sites/{code}/care")
    @ResponseStatus(HttpStatus.CREATED)
    public CareView care(@PathVariable String code, @Valid @RequestBody CareRequest req) {
        return zoo.care(code, new ZooService.CareRequest(req.animalId(), req.type(), req.keeper(), req.notes()));
    }

    @GetMapping("/sites/{code}/care")
    public List<CareView> recentCare(@PathVariable String code, @RequestParam(defaultValue = "20") int limit) {
        return zoo.recentCare(code, limit);
    }

    /** DELETE - sell an animal. */
    @DeleteMapping("/sites/{code}/animals/{animalId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sell(@PathVariable String code, @PathVariable long animalId) {
        zoo.sellAnimal(code, animalId);
    }

    /** SEARCH - JSON list of sites housing an animal type. */
    @GetMapping("/search")
    public List<SiteView> search(@RequestParam AnimalType type) {
        return zoo.search(type);
    }

    /** Animal image without counting a visit (used by the UI and docs). */
    @GetMapping("/animals/{animalId}/image")
    public ResponseEntity<byte[]> animalImage(@PathVariable long animalId) {
        ImageService.Image img = zoo.animalImage(animalId);
        return ResponseEntity.ok().contentType(img.mediaType()).cacheControl(CacheControl.noCache()).body(img.bytes());
    }
}
