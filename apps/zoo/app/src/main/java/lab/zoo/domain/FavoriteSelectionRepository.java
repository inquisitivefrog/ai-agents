package lab.zoo.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface FavoriteSelectionRepository extends JpaRepository<FavoriteSelection, Long> {

    /** [AnimalType, count] for every type that was ever picked. */
    @Query("select f.animalType, count(f) from FavoriteSelection f group by f.animalType")
    List<Object[]> countByType();
}
