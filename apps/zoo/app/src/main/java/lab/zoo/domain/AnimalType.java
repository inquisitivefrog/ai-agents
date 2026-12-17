package lab.zoo.domain;

import java.util.Locale;

/**
 * Animal types a visitor can pick as their favorite. Each type is one themed area on the map, holding one
 * exhibit per species. Declaration order is the order the trail passes the areas, starting at the entrance.
 * {@link #folder()} names the image folders: {@code images/group/zoo_<folder>.jpeg} and
 * {@code images/individual/<folder>/}.
 */
public enum AnimalType {
    BIG_CATS("Big Cats", "#d97706"),
    PRIMATES("Primates", "#7c3aed"),
    HERDS("Herds", "#ca8a04"),
    UNGULATES("Ungulates", "#92400e"),
    RAPTORS("Raptors", "#be185d"),
    POLAR("Polar", "#0e7490"),
    OPEN_SEA("Open Sea", "#1d4ed8"),
    RODENTS("Rodents", "#4d7c0f");

    private final String label;
    private final String color;

    AnimalType(String label, String color) {
        this.label = label;
        this.color = color;
    }

    public String label() {
        return label;
    }

    public String color() {
        return color;
    }

    public String folder() {
        return name().toLowerCase(Locale.ROOT);
    }
}
