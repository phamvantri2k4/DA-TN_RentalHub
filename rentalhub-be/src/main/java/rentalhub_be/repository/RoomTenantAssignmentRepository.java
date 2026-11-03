package rentalhub_be.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.RoomTenantAssignment;

public interface RoomTenantAssignmentRepository extends JpaRepository<RoomTenantAssignment, Long> {

    List<RoomTenantAssignment> findByRoom_IdAndStatusOrderByCreatedAtAscIdAsc(Long roomId, String status);
}
