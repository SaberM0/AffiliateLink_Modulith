package ma.youcode.affiliatelink.offer.repository;

import ma.youcode.affiliatelink.offer.entity.Campaign;
import ma.youcode.affiliatelink.offer.entity.CampaignStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CampaignRepository extends JpaRepository<Campaign, Long> {

    List<Campaign> findByStatus(CampaignStatus status);

    List<Campaign> findByOffreId(Long offreId);

    Optional<Campaign> findByOffreIdAndStatus(Long offreId, CampaignStatus status);

    @Query(
            value = "SELECT c FROM Campaign c WHERE c.offre.advertiserId = :advertiserId",
            countQuery = "SELECT COUNT(c) FROM Campaign c WHERE c.offre.advertiserId = :advertiserId"
    )
    Page<Campaign> findAllByAdvertiserId(@Param("advertiserId") Long advertiserId, Pageable pageable);

    @Query("SELECT c FROM Campaign c WHERE c.offre.advertiserId = :advertiserId AND c.status = :status")
    List<Campaign> findActiveCampaignsByAdvertiserId(@Param("advertiserId") Long advertiserId,
                                                    @Param("status") CampaignStatus status);                                                                     
}