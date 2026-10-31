package rentalhub_be.repository;

import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.RentalRequest;

public interface RentalRequestRepository extends JpaRepository<RentalRequest, Long> {

    boolean existsByRenter_IdAndRoom_IdAndRequestTypeAndStatusIn(
            Long renterId, Long roomId, String requestType, Collection<String> statuses);
}
