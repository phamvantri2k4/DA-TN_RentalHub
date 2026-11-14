package rentalhub_be.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.Amenity;

public interface AmenityRepository extends JpaRepository<Amenity, Long> {

    List<Amenity> findByActiveTrueOrderByCategoryAscNameAsc();

    @Query("SELECT a.id FROM Amenity a WHERE a.code IN :codes AND a.active = true")
    List<Long> findActiveIdsByCodes(@Param("codes") List<String> codes);
}
