package lab.zoo.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Increments are single UPDATE statements so concurrent consumers (one per Tomcat) never lose counts.
 */
public interface SiteCounterRepository extends JpaRepository<SiteCounter, Long> {

    @Modifying
    @Query(value = """
            UPDATE site_counter SET
              create_count = create_count + :c,
              read_count   = read_count   + :r,
              update_count = update_count + :u,
              delete_count = delete_count + :d,
              search_count = search_count + :s
            WHERE site_id = :siteId
            """, nativeQuery = true)
    int increment(@Param("siteId") long siteId, @Param("c") long c, @Param("r") long r,
                  @Param("u") long u, @Param("d") long d, @Param("s") long s);
}
