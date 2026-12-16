package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import jakarta.persistence.LockModeType;
import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommissionRepository extends JpaRepository<Commission, UUID> {

    Optional<Commission> findByConversionId(UUID conversionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Commission c WHERE c.id = :id")
    Optional<Commission> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            SELECT c.participationId AS participationId,
                   c.status AS status,
                   COUNT(c) AS commissionCount,
                   SUM(c.amount) AS totalAmount
            FROM Commission c
            WHERE c.participationId IN :participationIds
            GROUP BY c.participationId, c.status
            """)
    List<ParticipationCommissionAggregate> aggregateByParticipationIds(
            @Param("participationIds") Collection<UUID> participationIds
    );

    @Query("""
            SELECT c.campaignId AS campaignId,
                   c.status AS status,
                   COUNT(c) AS commissionCount,
                   SUM(c.amount) AS totalAmount
            FROM Commission c
            WHERE c.campaignId IN :campaignIds
            GROUP BY c.campaignId, c.status
            """)
    List<CampaignCommissionAggregate> aggregateByCampaignIds(@Param("campaignIds") Collection<Long> campaignIds);

    List<Commission> findByParticipationIdInAndStatusOrderByCreatedAtAscIdAsc(
            Collection<UUID> participationIds,
            CommissionStatus status
    );

    List<Commission> findByCampaignIdInAndStatusOrderByCreatedAtAscIdAsc(
            Collection<Long> campaignIds,
            CommissionStatus status
    );

    interface ParticipationCommissionAggregate {
        UUID getParticipationId();

        CommissionStatus getStatus();

        Long getCommissionCount();

        java.math.BigDecimal getTotalAmount();
    }

    interface CampaignCommissionAggregate {
        Long getCampaignId();

        CommissionStatus getStatus();

        Long getCommissionCount();

        java.math.BigDecimal getTotalAmount();
    }
}
