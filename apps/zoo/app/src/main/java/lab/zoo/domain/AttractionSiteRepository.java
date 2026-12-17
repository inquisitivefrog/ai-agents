package lab.zoo.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttractionSiteRepository extends JpaRepository<AttractionSite, Long> {
    Optional<AttractionSite> findByCode(String code);

    List<AttractionSite> findAllByOrderByTrailOrderAsc();

    List<AttractionSite> findByAnimalTypeOrderByTrailOrderAsc(AnimalType type);
}
