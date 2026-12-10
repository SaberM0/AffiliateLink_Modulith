package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ParticipationRepository extends JpaRepository<Participation, UUID> {

    boolean existsByPublisherIdAndCampaignId(Long publisherId, Long campaignId);

    boolean existsByAffiliateCode(String affiliateCode);

    Optional<Participation> findByAffiliateCode(String affiliateCode);
}
