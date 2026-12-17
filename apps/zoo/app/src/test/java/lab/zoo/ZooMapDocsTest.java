package lab.zoo;

import lab.zoo.domain.AnimalType;
import lab.zoo.service.MapService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Renders the map from the seeded exhibits. With -Dzoo.docs.out=../docs/images (see Makefile target "map")
 * it also writes the SVGs used in the documentation.
 */
@SpringBootTest
@ActiveProfiles("local")
class ZooMapDocsTest {

    @Autowired
    MapService maps;

    @Test
    void rendersBaseAndHighlightedMaps() throws Exception {
        String base = maps.svg(null);
        String bigCats = maps.svg(AnimalType.BIG_CATS);
        assertThat(base).startsWith("<svg").contains("id=\"trail\"").doesNotContain("area highlighted")
                .contains("70 exhibits in 8 areas");
        assertThat(bigCats).contains("Your favorite: Big Cats - 6 exhibits highlighted");
        assertThat(maps.svg(null)).isEqualTo(base); // deterministic

        String out = System.getProperty("zoo.docs.out");
        if (out != null && !out.isBlank() && !out.startsWith("${")) {
            Path dir = Path.of(out);
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("zoo-map.svg"), base);
            Files.writeString(dir.resolve("zoo-map-big-cats.svg"), bigCats);
        }
    }
}
