package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface CampaignBudgetRepository extends JpaRepository<CampaignBudget, Long> {

    @Modifying
    @Query(
            value = """
                    INSERT INTO affiliate_campaign_budget (campaign_id, total_budget, remaining_budget, exhausted, updated_at)
                    VALUES (:campaignId, :totalBudget, :totalBudget, false, :now)
                    ON CONFLICT (campaign_id) DO NOTHING
                    """,
            nativeQuery = true
    )
    void insertIfAbsent(@Param("campaignId") Long campaignId,
                        @Param("totalBudget") BigDecimal totalBudget,
                        @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM CampaignBudget b WHERE b.campaignId = :campaignId")
    Optional<CampaignBudget> findByCampaignIdForUpdate(@Param("campaignId") Long campaignId);
}
