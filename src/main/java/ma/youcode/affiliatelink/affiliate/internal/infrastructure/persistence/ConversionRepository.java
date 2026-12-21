package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversionRepository extends JpaRepository<Conversion, UUID> {

    @Query("""
            SELECT c.participationId AS participationId, COUNT(c) AS conversionCount
            FROM Conversion c
            WHERE c.participationId IN :participationIds
            GROUP BY c.participationId
            """)
    List<ParticipationConversionAggregate> aggregateByParticipationIds(
            @Param("participationIds") Collection<UUID> participationIds
    );

    @Query("""
            SELECT c.campaignId AS campaignId, COUNT(c) AS conversionCount
            FROM Conversion c
            WHERE c.campaignId IN :campaignIds
            GROUP BY c.campaignId
            """)
    List<CampaignConversionAggregate> aggregateByCampaignIds(@Param("campaignIds") Collection<Long> campaignIds);

    Optional<Conversion> findByAdvertiserIdAndOrderId(Long advertiserId, String orderId);

    interface ParticipationConversionAggregate {
        UUID getParticipationId();

        Long getConversionCount();
    }

    interface CampaignConversionAggregate {
        Long getCampaignId();

        Long getConversionCount();
    }
}
