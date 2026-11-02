package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.RentalContract;

public interface RentalContractRepository extends JpaRepository<RentalContract, Long> {

    boolean existsByRentalRequest_Id(Long rentalRequestId);

    Optional<RentalContract> findByRentalRequest_Id(Long rentalRequestId);

    Optional<RentalContract> findByRoom_IdAndStatus(Long roomId, String status);
}
