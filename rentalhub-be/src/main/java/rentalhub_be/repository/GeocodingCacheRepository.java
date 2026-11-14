package rentalhub_be.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import rentalhub_be.entities.GeocodingCache;

public interface GeocodingCacheRepository extends JpaRepository<GeocodingCache, Long> {

    Optional<GeocodingCache> findByQueryKey(String queryKey);
}
