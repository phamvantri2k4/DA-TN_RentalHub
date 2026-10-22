package rentalhub_be.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.Room;

public interface RoomRepository extends JpaRepository<Room, Long> {

    boolean existsByHostel_IdAndName(Long hostelId, String name);
}
