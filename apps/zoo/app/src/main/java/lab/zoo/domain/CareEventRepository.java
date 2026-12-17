package lab.zoo.domain;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CareEventRepository extends JpaRepository<CareEvent, Long> {
    List<CareEvent> findBySiteIdOrderByPerformedAtDesc(Long siteId, Pageable page);
}
