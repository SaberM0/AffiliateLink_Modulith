package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ClickRepository extends JpaRepository<Click, UUID> {

    @Query("""
            SELECT c.participationId AS participationId,
                   SUM(CASE WHEN c.billable = true THEN 1 ELSE 0 END) AS billableClicks,
                   SUM(CASE WHEN c.billable = false THEN 1 ELSE 0 END) AS nonBillableClicks
            FROM Click c
            WHERE c.participationId IN :participationIds
            GROUP BY c.participationId
            """)
    List<ParticipationClickAggregate> aggregateByParticipationIds(
            @Param("participationIds") Collection<UUID> participationIds
    );

    @Query("""
            SELECT c.campaignId AS campaignId,
                   SUM(CASE WHEN c.billable = true THEN 1 ELSE 0 END) AS billableClicks,
                   SUM(CASE WHEN c.billable = false THEN 1 ELSE 0 END) AS nonBillableClicks
            FROM Click c
            WHERE c.campaignId IN :campaignIds
            GROUP BY c.campaignId
            """)
    List<CampaignClickAggregate> aggregateByCampaignIds(@Param("campaignIds") Collection<Long> campaignIds);

    Optional<Click> findByClickId(UUID clickId);

    boolean existsByParticipationIdAndIpHashAndBillableTrueAndCreatedAtAfter(
            UUID participationId,
            String ipHash,
            Instant createdAt
    );

    interface ParticipationClickAggregate {
        UUID getParticipationId();

        Long getBillableClicks();

        Long getNonBillableClicks();
    }

    interface CampaignClickAggregate {
        Long getCampaignId();

        Long getBillableClicks();

        Long getNonBillableClicks();
    }
}
