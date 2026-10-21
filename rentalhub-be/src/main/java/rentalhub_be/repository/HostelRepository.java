package rentalhub_be.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.Hostel;

public interface HostelRepository extends JpaRepository<Hostel, Long> {
}
