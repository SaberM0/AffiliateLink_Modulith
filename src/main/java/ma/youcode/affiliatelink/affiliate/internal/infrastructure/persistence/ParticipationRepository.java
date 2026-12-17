package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.domain.ParticipationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ParticipationRepository extends JpaRepository<Participation, UUID> {

    Page<Participation> findByPublisherId(Long publisherId, Pageable pageable);

    boolean existsByPublisherIdAndCampaignId(Long publisherId, Long campaignId);

    boolean existsByAffiliateCode(String affiliateCode);

    Optional<Participation> findByAffiliateCode(String affiliateCode);

    List<Participation> findByCampaignIdAndStatus(Long campaignId, ParticipationStatus status);
}
