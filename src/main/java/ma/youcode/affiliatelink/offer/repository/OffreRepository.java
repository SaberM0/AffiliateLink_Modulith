package ma.youcode.affiliatelink.offer.repository;

import jakarta.persistence.LockModeType;
import ma.youcode.affiliatelink.offer.entity.Offre;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OffreRepository extends JpaRepository<Offre, Long>, JpaSpecificationExecutor<Offre> {
    List<Offre> findByAdvertiserId(Long advertiserId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Offre o WHERE o.id = :offreId")
    Optional<Offre> findByIdForUpdate(@Param("offreId") Long offreId);
}
