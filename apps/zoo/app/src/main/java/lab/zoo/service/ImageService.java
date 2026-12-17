package lab.zoo.service;

import lab.zoo.config.ZooProperties;
import lab.zoo.domain.AnimalType;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Loads images from zoo.images-dir, laid out the way they are generated (see ADR 0015):
 * <pre>
 *   group/zoo_&lt;type folder&gt;.jpeg                      one image per animal type (map area)
 *   individual/&lt;type folder&gt;/zoo_&lt;image name&gt;.jpeg   one image per species
 * </pre>
 * Any of jpg, jpeg, png, webp, gif or svg is accepted. Images are looked up on every request, so new
 * files are picked up without a restart. A missing image yields a generated SVG placeholder.
 */
@Service
public class ImageService {

    public record Image(byte[] bytes, MediaType mediaType, boolean placeholder) {
    }

    public static final String NAME_PATTERN = "[a-z0-9][a-z0-9_-]{0,63}";
    private static final String[] EXTS = {"jpeg", "jpg", "png", "webp", "gif", "svg"};
    private static final Map<String, MediaType> MEDIA = Map.of(
            "jpg", MediaType.IMAGE_JPEG,
            "jpeg", MediaType.IMAGE_JPEG,
            "png", MediaType.IMAGE_PNG,
            "webp", MediaType.parseMediaType("image/webp"),
            "gif", MediaType.IMAGE_GIF,
            "svg", MediaType.parseMediaType("image/svg+xml"));

    private final Path dir;

    public ImageService(ZooProperties props) {
        this.dir = Path.of(props.imagesDir());
    }

    /** Species image: individual/&lt;type&gt;/zoo_&lt;name&gt;, then the legacy flat &lt;name&gt;. */
    public Image animal(AnimalType type, String imageName, String caption) {
        if (imageName != null && imageName.matches(NAME_PATTERN)) {
            List<Path> bases = new ArrayList<>();
            if (type != null) {
                bases.add(dir.resolve("individual").resolve(type.folder()).resolve("zoo_" + imageName));
            }
            bases.add(dir.resolve(imageName));
            for (Path base : bases) {
                Image img = first(base);
                if (img != null) return img;
            }
        }
        return placeholder(caption);
    }

    /** Group image for an animal type: group/zoo_&lt;type&gt;. */
    public Image group(AnimalType type) {
        Image img = first(dir.resolve("group").resolve("zoo_" + type.folder()));
        return img != null ? img : placeholder(type.label());
    }

    private static Image first(Path base) {
        for (String ext : EXTS) {
            Path p = base.resolveSibling(base.getFileName() + "." + ext);
            if (Files.isRegularFile(p)) {
                try {
                    return new Image(Files.readAllBytes(p), MEDIA.get(ext), false);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
        return null;
    }

    public Image placeholder(String caption) {
        String text = escape(caption == null ? "Animal" : caption);
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg" width="640" height="480" viewBox="0 0 640 480">
                  <rect width="640" height="480" fill="#e7efe3"/>
                  <circle cx="320" cy="210" r="110" fill="#c6d8bd"/>
                  <path d="M250 240 q70 -120 140 0 q-70 50 -140 0z" fill="#8aa97b"/>
                  <text x="320" y="390" font-family="sans-serif" font-size="34" text-anchor="middle"
                        fill="#2f4a2a">%s</text>
                  <text x="320" y="430" font-family="sans-serif" font-size="16" text-anchor="middle"
                        fill="#5b7353">image not provided yet</text>
                </svg>
                """.formatted(text);
        return new Image(svg.getBytes(StandardCharsets.UTF_8), MediaType.parseMediaType("image/svg+xml"), true);
    }

    static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
