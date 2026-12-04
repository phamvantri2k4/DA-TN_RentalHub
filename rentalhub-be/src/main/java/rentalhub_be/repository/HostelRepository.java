package rentalhub_be.repository;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Hostel;

public interface HostelRepository extends JpaRepository<Hostel, Long> {

    Page<Hostel> findByOwner_Id(Long ownerId, Pageable pageable);

    List<Hostel> findByOwner_IdOrderByNameAsc(Long ownerId);

    List<Hostel> findAllByOrderByNameAsc();

    long countByOwner_Id(Long ownerId);

    @Query("""
            SELECT h FROM Hostel h
            WHERE h.owner.id = :ownerId
              AND (LOWER(h.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(h.address) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(h.ward) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(h.province) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<Hostel> searchByOwner(
            @Param("ownerId") Long ownerId,
            @Param("keyword") String keyword,
            Pageable pageable);
}
