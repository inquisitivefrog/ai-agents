package lab.zoo.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AnimalRepository extends JpaRepository<Animal, Long> {
    List<Animal> findBySiteIdAndActiveTrueOrderByIdAsc(Long siteId);

    List<Animal> findByActiveTrueOrderByIdAsc();

    Optional<Animal> findByIdAndSiteId(Long id, Long siteId);
}
