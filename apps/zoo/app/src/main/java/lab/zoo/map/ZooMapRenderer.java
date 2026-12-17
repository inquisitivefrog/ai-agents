package lab.zoo.map;

import lab.zoo.domain.AnimalType;
import lab.zoo.service.Views.SiteView;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Generates the zoo map as SVG. One themed area per {@link AnimalType} sits around a central lake; each
 * area lists its exhibits, numbered in trail order. The walking trail is a smooth closed loop from the
 * entrance past every area's gate, in {@link AnimalType} declaration order (clockwise). When a favorite type
 * is given, its area is highlighted (gold frame, pulsing gate, ★) and the other areas are dimmed.
 *
 * <p>The layout is computed from each exhibit's type and trail order, so the database stores no
 * coordinates. Output is deterministic for a given exhibit list and favorite, so it is safe to cache.
 * See docs/decisions/0010-zoo-map-generation.md and 0015-exhibits-and-animal-types.md.
 */
@Component
public class ZooMapRenderer {

    public static final int WIDTH = 1620;
    public static final int HEIGHT = 1130;
    static final double ENTRANCE_X = 810, ENTRANCE_Y = 1040;
    static final double LAKE_X = 810, LAKE_Y = 665, LAKE_RX = 250, LAKE_RY = 125;
    static final double GROUNDS_X = 40, GROUNDS_Y = 110, GROUNDS_W = 1540, GROUNDS_H = 930;
    static final double AREA_W = 320, AREA_H = 210;
    static final double COMPASS_X = 1545, COMPASS_Y = 62;

    /** Area slots clockwise from the entrance: top-left corner of the area box and its gate on the trail. */
    private static final double[][] SLOTS = {
            // x,    y,    gateX, gateY
            {60, 730, 415, 835},    // bottom left
            {60, 440, 415, 545},    // middle left
            {60, 140, 415, 395},    // top left
            {450, 140, 610, 395},   // top, second
            {850, 140, 1010, 395},  // top, third
            {1240, 140, 1205, 395}, // top right
            {1240, 440, 1205, 545}, // middle right
            {1240, 730, 1205, 835}, // bottom right
    };

    record Pt(double x, double y) {
        Pt plus(Pt o) { return new Pt(x + o.x, y + o.y); }
        Pt minus(Pt o) { return new Pt(x - o.x, y - o.y); }
        Pt times(double k) { return new Pt(x * k, y * k); }
        double dist(Pt o) { return Math.hypot(x - o.x, y - o.y); }
    }

    record Area(AnimalType type, double x, double y, Pt gate, List<SiteView> exhibits) {
        boolean contains(Pt p, double margin) {
            return p.x > x - margin && p.x < x + AREA_W + margin && p.y > y - margin && p.y < y + AREA_H + margin;
        }
    }

    public String render(List<SiteView> sites, AnimalType favorite) {
        List<Area> areas = layout(sites);
        List<Pt> loop = new ArrayList<>();
        loop.add(new Pt(ENTRANCE_X, ENTRANCE_Y));
        areas.forEach(a -> loop.add(a.gate()));

        StringBuilder svg = new StringBuilder(64_000);
        svg.append("""
                <svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d" \
                font-family="Helvetica, Arial, sans-serif" role="img" aria-label="Zoo map">
                <title>Riverbend Zoo visitor map%s</title>
                <defs>
                  <pattern id="grass" width="24" height="24" patternUnits="userSpaceOnUse">
                    <rect width="24" height="24" fill="#dcebc9"/>
                    <path d="M4 18 l2 -5 l2 5 M15 9 l2 -5 l2 5" stroke="#c4dbab" stroke-width="1.2" fill="none"/>
                  </pattern>
                  <radialGradient id="water" cx="50%%" cy="45%%" r="60%%">
                    <stop offset="0" stop-color="#bfe0f2"/><stop offset="1" stop-color="#7fb5d9"/>
                  </radialGradient>
                  <filter id="glow" x="-20%%" y="-20%%" width="140%%" height="140%%">
                    <feGaussianBlur stdDeviation="6" result="b"/>
                    <feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge>
                  </filter>
                </defs>
                <rect width="%d" height="%d" fill="#f6f2e7"/>
                """.formatted(WIDTH, HEIGHT, WIDTH, HEIGHT,
                favorite == null ? "" : " - highlighting " + esc(favorite.label()), WIDTH, HEIGHT));

        header(svg, sites, favorite);
        svg.append(fmt("<rect x=\"%.0f\" y=\"%.0f\" width=\"%.0f\" height=\"%.0f\" rx=\"38\" fill=\"url(#grass)\" "
                + "stroke=\"#5f7f4f\" stroke-width=\"6\" stroke-dasharray=\"2 10\" stroke-linecap=\"round\"/>\n",
                GROUNDS_X, GROUNDS_Y, GROUNDS_W, GROUNDS_H));

        // lake
        svg.append(fmt("<ellipse cx=\"%.0f\" cy=\"%.0f\" rx=\"%.0f\" ry=\"%.0f\" fill=\"url(#water)\" "
                + "stroke=\"#6aa2c8\" stroke-width=\"3\"/>\n", LAKE_X, LAKE_Y, LAKE_RX, LAKE_RY));
        svg.append(fmt("<path d=\"M%.0f %.0f q40 -14 80 0 q40 14 80 0\" stroke=\"#e9f5fb\" stroke-width=\"2\" "
                + "fill=\"none\" opacity=\"0.8\"/>\n", LAKE_X - 80, LAKE_Y + 30));
        svg.append(fmt("<text x=\"%.0f\" y=\"%.0f\" font-size=\"20\" font-style=\"italic\" fill=\"#2f5f80\" "
                + "text-anchor=\"middle\">Central Lake</text>\n", LAKE_X, LAKE_Y - 4));

        List<Pt> trailSamples = sampleTrail(loop);
        trees(svg, areas, trailSamples);
        for (Area a : areas) {
            spur(svg, a);
        }
        trail(svg, loop);
        entrance(svg);
        compass(svg);
        for (Area a : areas) {
            area(svg, a, favorite);
        }

        svg.append(fmt("<text x=\"%d\" y=\"%d\" font-size=\"15\" fill=\"#5a5a4f\" text-anchor=\"middle\">"
                + "Follow the dashed trail clockwise from the Main Entrance. Tap your ticket at each numbered "
                + "exhibit to see the animal.</text>\n", WIDTH / 2, HEIGHT - 20));
        svg.append("</svg>\n");
        return svg.toString();
    }

    /** Groups exhibits by type and assigns each type a slot, in enum (trail) order. */
    static List<Area> layout(List<SiteView> sites) {
        Map<AnimalType, List<SiteView>> byType = new EnumMap<>(AnimalType.class);
        sites.stream().sorted(Comparator.comparingInt(SiteView::trailOrder))
                .forEach(s -> byType.computeIfAbsent(s.animalType(), k -> new ArrayList<>()).add(s));
        List<Area> areas = new ArrayList<>();
        for (AnimalType t : AnimalType.values()) {
            double[] slot = SLOTS[t.ordinal() % SLOTS.length];
            areas.add(new Area(t, slot[0], slot[1], new Pt(slot[2], slot[3]), byType.getOrDefault(t, List.of())));
        }
        return areas;
    }

    private void header(StringBuilder svg, List<SiteView> sites, AnimalType favorite) {
        svg.append("<text x=\"40\" y=\"48\" font-size=\"32\" font-weight=\"700\" fill=\"#2d3b24\">"
                + "Riverbend Zoo</text>\n");
        String sub;
        if (favorite == null) {
            sub = sites.size() + " exhibits in " + AnimalType.values().length + " areas on one walking trail";
        } else {
            long n = sites.stream().filter(s -> s.animalType() == favorite).count();
            sub = "Your favorite: " + favorite.label() + " - " + n + (n == 1 ? " exhibit" : " exhibits")
                    + " highlighted";
        }
        svg.append("<text x=\"40\" y=\"78\" font-size=\"17\" fill=\"#55604c\">").append(esc(sub)).append("</text>\n");

        double x = 600;
        for (AnimalType t : AnimalType.values()) {
            boolean fav = t == favorite;
            svg.append(fmt("<circle cx=\"%.0f\" cy=\"60\" r=\"%d\" fill=\"%s\"%s/>\n", x, fav ? 10 : 8, t.color(),
                    fav ? " stroke=\"#f59e0b\" stroke-width=\"4\"" : ""));
            svg.append(fmt("<text x=\"%.0f\" y=\"65\" font-size=\"14\" fill=\"#3b4433\"%s>%s</text>\n", x + 14,
                    fav ? " font-weight=\"700\"" : "", esc(t.label())));
            x += 30 + t.label().length() * 8.2;
        }
    }

    /** Short path from the trail gate to the area box. */
    private void spur(StringBuilder svg, Area a) {
        Pt edge = new Pt(Math.clamp(a.gate().x, a.x() + 24, a.x() + AREA_W - 24),
                Math.clamp(a.gate().y, a.y(), a.y() + AREA_H));
        svg.append(fmt("<path d=\"M%.1f %.1f L%.1f %.1f\" stroke=\"#e2cfa6\" stroke-width=\"12\" "
                + "stroke-linecap=\"round\"/>\n", a.gate().x, a.gate().y, edge.x, edge.y));
    }

    private void trail(StringBuilder svg, List<Pt> loop) {
        String d = catmullRomClosed(loop);
        svg.append("<path d=\"").append(d).append("\" fill=\"none\" stroke=\"#b79f74\" stroke-width=\"26\" "
                + "stroke-linejoin=\"round\" opacity=\"0.55\"/>\n");
        svg.append("<path d=\"").append(d).append("\" fill=\"none\" stroke=\"#e2cfa6\" stroke-width=\"20\" "
                + "stroke-linejoin=\"round\"/>\n");
        svg.append("<path id=\"trail\" d=\"").append(d).append("\" fill=\"none\" stroke=\"#ffffff\" "
                + "stroke-width=\"2.5\" stroke-dasharray=\"8 9\"/>\n");
        int n = loop.size();
        for (int i = 0; i < n; i++) {
            Pt p0 = loop.get((i - 1 + n) % n), p1 = loop.get(i), p2 = loop.get((i + 1) % n), p3 = loop.get((i + 2) % n);
            Pt c1 = p1.plus(p2.minus(p0).times(1 / 6.0));
            Pt c2 = p2.minus(p3.minus(p1).times(1 / 6.0));
            Pt mid = p1.plus(c1.times(3)).plus(c2.times(3)).plus(p2).times(1 / 8.0);
            Pt tan = c1.minus(p1).times(0.75).plus(c2.minus(c1).times(1.5)).plus(p2.minus(c2).times(0.75));
            double deg = Math.toDegrees(Math.atan2(tan.y, tan.x));
            svg.append(fmt("<path d=\"M-7 -6 L7 0 L-7 6 z\" fill=\"#8a6d3b\" "
                    + "transform=\"translate(%.1f %.1f) rotate(%.1f)\"/>\n", mid.x, mid.y, deg));
        }
    }

    private void entrance(StringBuilder svg) {
        svg.append(fmt("""
                <g transform="translate(%.0f %.0f)">
                  <rect x="-62" y="-14" width="124" height="28" rx="6" fill="#7a5230"/>
                  <rect x="-70" y="-30" width="16" height="44" fill="#5c3c22"/><rect x="54" y="-30" width="16" height="44" fill="#5c3c22"/>
                  <text y="5" font-size="13" font-weight="700" fill="#fff" text-anchor="middle">MAIN ENTRANCE</text>
                  <text y="34" font-size="13" fill="#5c3c22" text-anchor="middle">Tickets &amp; zoo map</text>
                </g>
                <g transform="translate(%.0f %.0f)">
                  <path d="M0 0 C-14 -18 -14 -34 0 -34 C14 -34 14 -18 0 0z" fill="#dc2626" stroke="#fff" stroke-width="2"/>
                  <circle cy="-24" r="5" fill="#fff"/>
                  <text x="14" y="-22" font-size="13" font-weight="700" fill="#b91c1c">You are here</text>
                </g>
                """, ENTRANCE_X, ENTRANCE_Y, ENTRANCE_X, ENTRANCE_Y - 34));
    }

    private void compass(StringBuilder svg) {
        svg.append(fmt("""
                <g transform="translate(%.0f %.0f)" opacity="0.85">
                  <circle r="26" fill="#fffdf5" stroke="#8b8b7a" stroke-width="2"/>
                  <path d="M0 -20 L6 0 L0 20 L-6 0z" fill="#8b8b7a"/><path d="M0 -20 L6 0 L-6 0z" fill="#b91c1c"/>
                  <text x="34" y="5" font-size="13" font-weight="700" fill="#444">N</text>
                </g>
                """, COMPASS_X, COMPASS_Y));
    }

    private void area(StringBuilder svg, Area a, AnimalType favorite) {
        boolean hit = favorite != null && a.type() == favorite;
        boolean dim = favorite != null && !hit;
        String color = a.type().color();
        svg.append(fmt("<g class=\"area%s\" data-type=\"%s\"%s>\n", hit ? " highlighted" : "", a.type().name(),
                dim ? " opacity=\"0.35\"" : ""));
        if (hit) {
            svg.append(fmt("  <rect x=\"%.0f\" y=\"%.0f\" width=\"%.0f\" height=\"%.0f\" rx=\"24\" fill=\"none\" "
                    + "stroke=\"#f59e0b\" stroke-width=\"7\" filter=\"url(#glow)\"/>\n",
                    a.x() - 4, a.y() - 4, AREA_W + 8, AREA_H + 8));
            svg.append(fmt("""
                      <circle cx="%.1f" cy="%.1f" r="20" fill="#fbbf24" fill-opacity="0.35">
                        <animate attributeName="r" values="18;32;18" dur="1.8s" repeatCount="indefinite"/>
                        <animate attributeName="fill-opacity" values="0.5;0.05;0.5" dur="1.8s" repeatCount="indefinite"/>
                      </circle>
                    """, a.gate().x, a.gate().y));
        }
        svg.append(fmt("  <rect x=\"%.0f\" y=\"%.0f\" width=\"%.0f\" height=\"%.0f\" rx=\"20\" fill=\"#fffdf6\" "
                + "fill-opacity=\"0.88\" stroke=\"%s\" stroke-width=\"2.5\"/>\n", a.x(), a.y(), AREA_W, AREA_H, color));
        svg.append(fmt("  <rect x=\"%.0f\" y=\"%.0f\" width=\"%.0f\" height=\"40\" rx=\"20\" fill=\"%s\" "
                + "fill-opacity=\"0.16\"/>\n", a.x(), a.y(), AREA_W, color));
        svg.append(fmt("  <text x=\"%.0f\" y=\"%.0f\" font-size=\"20\" font-weight=\"700\" fill=\"%s\">%s%s</text>\n",
                a.x() + 18, a.y() + 27, color, hit ? "★ " : "", esc(a.type().label())));
        int n = a.exhibits().size();
        svg.append(fmt("  <text x=\"%.0f\" y=\"%.0f\" font-size=\"13\" fill=\"#5b6152\" text-anchor=\"end\">"
                + "%d %s</text>\n", a.x() + AREA_W - 18, a.y() + 26, n, n == 1 ? "exhibit" : "exhibits"));

        int rows = Math.max(1, (n + 1) / 2);
        for (int i = 0; i < n; i++) {
            SiteView s = a.exhibits().get(i);
            double cx = a.x() + 24 + (i / rows) * 150;
            double cy = a.y() + 60 + (i % rows) * 21;
            svg.append(fmt("  <g class=\"exhibit\" data-site=\"%s\">"
                            + "<circle cx=\"%.0f\" cy=\"%.0f\" r=\"9.5\" fill=\"%s\"/>"
                            + "<text x=\"%.0f\" y=\"%.0f\" font-size=\"%s\" font-weight=\"700\" fill=\"#fff\" "
                            + "text-anchor=\"middle\">%d</text>"
                            + "<text x=\"%.0f\" y=\"%.0f\" font-size=\"13\" fill=\"#24301c\">%s</text></g>\n",
                    esc(s.code()), cx, cy, color, cx, cy + 3.8, s.trailOrder() > 9 ? "10" : "11", s.trailOrder(),
                    cx + 15, cy + 4.5, esc(s.name() + (s.animals().isEmpty() ? " (empty)" : ""))));
        }
        // gate marker on the trail
        svg.append(fmt("  <circle cx=\"%.1f\" cy=\"%.1f\" r=\"11\" fill=\"%s\" stroke=\"#fff\" stroke-width=\"3\"/>\n",
                a.gate().x, a.gate().y, color));
        svg.append("</g>\n");
    }

    private void trees(StringBuilder svg, List<Area> areas, List<Pt> trail) {
        Random rnd = new Random(42);
        int placed = 0;
        for (int attempt = 0; attempt < 6000 && placed < 70; attempt++) {
            Pt p = new Pt(GROUNDS_X + 24 + rnd.nextDouble() * (GROUNDS_W - 48),
                    GROUNDS_Y + 24 + rnd.nextDouble() * (GROUNDS_H - 48));
            if (areas.stream().anyMatch(a -> a.contains(p, 22))) continue;
            double lx = (p.x - LAKE_X) / (LAKE_RX + 28), ly = (p.y - LAKE_Y) / (LAKE_RY + 28);
            if (lx * lx + ly * ly < 1) continue;
            if (trail.stream().anyMatch(t -> p.dist(t) < 32)) continue;
            if (p.dist(new Pt(ENTRANCE_X, ENTRANCE_Y)) < 110) continue;
            double r = 8 + rnd.nextDouble() * 8;
            svg.append(fmt("<circle cx=\"%.1f\" cy=\"%.1f\" r=\"%.1f\" fill=\"%s\" opacity=\"0.9\"/>\n",
                    p.x, p.y, r, rnd.nextBoolean() ? "#7fa766" : "#6a9455"));
            svg.append(fmt("<circle cx=\"%.1f\" cy=\"%.1f\" r=\"%.1f\" fill=\"#9cc386\" opacity=\"0.7\"/>\n",
                    p.x - r * 0.3, p.y - r * 0.3, r * 0.45));
            placed++;
        }
    }

    /** Closed Catmull-Rom spline through the points, expressed as cubic Beziers. */
    static String catmullRomClosed(List<Pt> pts) {
        int n = pts.size();
        StringBuilder d = new StringBuilder(fmt("M%.1f %.1f", pts.get(0).x, pts.get(0).y));
        for (int i = 0; i < n; i++) {
            Pt p0 = pts.get((i - 1 + n) % n), p1 = pts.get(i), p2 = pts.get((i + 1) % n), p3 = pts.get((i + 2) % n);
            Pt c1 = p1.plus(p2.minus(p0).times(1 / 6.0));
            Pt c2 = p2.minus(p3.minus(p1).times(1 / 6.0));
            d.append(fmt(" C%.1f %.1f %.1f %.1f %.1f %.1f", c1.x, c1.y, c2.x, c2.y, p2.x, p2.y));
        }
        return d.append(" Z").toString();
    }

    /** Points along the spline, used to keep trees off the trail. */
    static List<Pt> sampleTrail(List<Pt> pts) {
        int n = pts.size();
        List<Pt> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Pt p0 = pts.get((i - 1 + n) % n), p1 = pts.get(i), p2 = pts.get((i + 1) % n), p3 = pts.get((i + 2) % n);
            Pt c1 = p1.plus(p2.minus(p0).times(1 / 6.0));
            Pt c2 = p2.minus(p3.minus(p1).times(1 / 6.0));
            for (int k = 0; k < 24; k++) {
                double t = k / 24.0, u = 1 - t;
                out.add(p1.times(u * u * u).plus(c1.times(3 * u * u * t)).plus(c2.times(3 * u * t * t))
                        .plus(p2.times(t * t * t)));
            }
        }
        return out;
    }

    private static String fmt(String pattern, Object... args) {
        return String.format(Locale.ROOT, pattern, args);
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
