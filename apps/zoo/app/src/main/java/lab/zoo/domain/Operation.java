package lab.zoo.domain;

/**
 * The five CRUDS operations counted per attraction site.
 * <ul>
 *   <li>CREATE - zookeepers buy a new animal for the site</li>
 *   <li>READ   - a visitor's ticket is sensed at the site's station (animal image returned)</li>
 *   <li>UPDATE - zookeepers care for an animal (feeding, shots, waste sample) or edit its record</li>
 *   <li>DELETE - zookeepers sell an animal from the site</li>
 *   <li>SEARCH - a visitor picks a favorite animal type and the site is highlighted on the map</li>
 * </ul>
 */
public enum Operation {
    CREATE, READ, UPDATE, DELETE, SEARCH
}
