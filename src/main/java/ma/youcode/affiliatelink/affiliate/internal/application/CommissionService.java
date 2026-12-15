package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.offer.CampaignDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Service gérant la création des commissions (CPC sur clic facturable, CPL/CPA sur conversion).
 */
@Service
@Transactional
public class CommissionService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final CommissionRepository commissionRepository;
    private final BudgetService budgetService;
    private final Clock clock;

    @Autowired
    public CommissionService(CommissionRepository commissionRepository, BudgetService budgetService) {
        this(commissionRepository, budgetService, Clock.systemUTC());
    }

    CommissionService(CommissionRepository commissionRepository, BudgetService budgetService, Clock clock) {
        this.commissionRepository = commissionRepository;
        this.budgetService = budgetService;
        this.clock = clock;
    }

    public BigDecimal calculateAmount(CampaignDto campaign, BigDecimal orderAmount) {
        if (campaign.isCpaPercent()) {
            return orderAmount.multiply(campaign.payoutValue())
                    .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
        }
        return campaign.payoutValue().setScale(2, RoundingMode.HALF_UP);
    }

    public Commission createCommissionForConversion(Conversion conversion, BigDecimal amount) {
        Commission commission = new Commission(
                conversion.getCampaignId(),
                conversion.getParticipationId(),
                conversion.getAdvertiserId(),
                conversion.getPublisherId(),
                conversion.getClickId(),
                conversion.getId(),
                amount,
                Instant.now(clock)
        );
        return commissionRepository.save(commission);
    }

    public Optional<Commission> createForBillableClick(Click click, Long publisherId, CampaignDto campaign) {
        if (!campaign.isCpc() || !click.isBillable()) {
            return Optional.empty();
        }
        BigDecimal amount = calculateAmount(campaign, null);
        if (!budgetService.tryReserveForClick(campaign, amount)) {
            return Optional.empty();
        }
        Commission commission = new Commission(
                click.getCampaignId(),
                click.getParticipationId(),
                click.getAdvertiserId(),
                publisherId,
                click.getClickId(),
                null,
                amount,
                Instant.now(clock)
        );
        return Optional.of(commissionRepository.save(commission));
    }
}
