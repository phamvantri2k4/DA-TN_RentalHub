package rentalhub_be.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.RentalContract;

public interface RentalContractRepository extends JpaRepository<RentalContract, Long> {

    boolean existsByRentalRequest_Id(Long rentalRequestId);

    Optional<RentalContract> findByRentalRequest_Id(Long rentalRequestId);

    Optional<RentalContract> findByRoom_IdAndStatus(Long roomId, String status);

    boolean existsByRenter_IdAndRoom_IdAndStatusIn(
            Long renterId, Long roomId, Collection<String> statuses);

    @EntityGraph(attributePaths = { "renter", "rentalRequest" })
    List<RentalContract> findByRoom_IdAndStatusInOrderByCreatedAtDescIdDesc(
            Long roomId, Collection<String> statuses);
}
