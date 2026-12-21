package ma.youcode.affiliatelink.affiliate.internal.application;

import ma.youcode.affiliatelink.affiliate.api.CommissionStatus;
import ma.youcode.affiliatelink.affiliate.internal.domain.CampaignBudget;
import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import ma.youcode.affiliatelink.affiliate.internal.domain.Participation;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CampaignBudgetRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ClickRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.CommissionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ConversionRepository;
import ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence.ParticipationRepository;
import ma.youcode.affiliatelink.common.exception.ResourceNotFoundException;
import ma.youcode.affiliatelink.offer.CampaignDto;
import ma.youcode.affiliatelink.offer.OfferApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final ConversionRepository conversionRepository;
    private final CommissionRepository commissionRepository;
    private final CampaignBudgetRepository campaignBudgetRepository;
    private final OfferApi offerApi;

    public DashboardService(ParticipationRepository participationRepository,
                            ClickRepository clickRepository,
                            ConversionRepository conversionRepository,
                            CommissionRepository commissionRepository,
                            CampaignBudgetRepository campaignBudgetRepository,
                            OfferApi offerApi) {
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.conversionRepository = conversionRepository;
        this.commissionRepository = commissionRepository;
        this.campaignBudgetRepository = campaignBudgetRepository;
        this.offerApi = offerApi;
    }

    public Page<PublisherParticipation> getPublisherParticipations(Long publisherId, Pageable pageable) {
        Page<Participation> participations = participationRepository.findByPublisherId(publisherId, pageable);
        if (participations.isEmpty()) {
            return participations.map(participation -> emptyPublisherParticipation(participation));
        }

        List<UUID> participationIds = participations.getContent().stream()
                .map(Participation::getId)
                .toList();
        Map<UUID, ClickTotals> clicks = indexParticipationClicks(clickRepository.aggregateByParticipationIds(participationIds));
        Map<UUID, Long> conversions = indexParticipationConversions(
                conversionRepository.aggregateByParticipationIds(participationIds)
        );
        Map<UUID, Map<CommissionStatus, CommissionTotals>> commissions = indexParticipationCommissions(
                commissionRepository.aggregateByParticipationIds(participationIds)
        );
        Map<UUID, List<RejectedCommission>> rejected = groupRejected(
                commissionRepository.findByParticipationIdInAndStatusOrderByCreatedAtAscIdAsc(
                        participationIds, CommissionStatus.REFUSEE
                ),
                Commission::getParticipationId
        );

        return participations.map(participation -> {
            UUID id = participation.getId();
            ClickTotals clickTotals = clicks.getOrDefault(id, ClickTotals.ZERO);
            return new PublisherParticipation(
                    id,
                    participation.getCampaignId(),
                    clickTotals.billableClicks(),
                    clickTotals.nonBillableClicks(),
                    conversions.getOrDefault(id, 0L),
                    commissionStatusTotals(commissions.get(id)),
                    rejected.getOrDefault(id, List.of())
            );
        });
    }

    public Page<AdvertiserCampaign> getAdvertiserCampaigns(Long advertiserId, Pageable pageable) {
        Page<CampaignDto> campaigns = offerApi.getCampaignsByAdvertiserId(advertiserId, pageable);
        if (campaigns.isEmpty()) {
            return campaigns.map(campaign -> emptyAdvertiserCampaign(campaign));
        }

        Map<Long, AdvertiserCampaign> aggregated = aggregateAdvertiserCampaigns(campaigns.getContent());
        return campaigns.map(campaign -> aggregated.get(campaign.id()));
    }

    public AdvertiserCampaign getAdvertiserCampaign(Long advertiserId, Long campaignId) {
        CampaignDto campaign = offerApi.getCampaign(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne", campaignId));
        if (!advertiserId.equals(campaign.advertiserId())) {
            throw new AccessDeniedException("La campagne appartient à un autre annonceur.");
        }
        return aggregateAdvertiserCampaigns(List.of(campaign)).get(campaignId);
    }

    private Map<Long, AdvertiserCampaign> aggregateAdvertiserCampaigns(List<CampaignDto> campaigns) {
        List<Long> campaignIds = campaigns.stream()
                .map(CampaignDto::id)
                .toList();
        Map<Long, ClickTotals> clicks = indexCampaignClicks(clickRepository.aggregateByCampaignIds(campaignIds));
        Map<Long, Long> conversions = indexCampaignConversions(conversionRepository.aggregateByCampaignIds(campaignIds));
        Map<Long, Map<CommissionStatus, CommissionTotals>> commissions = indexCampaignCommissions(
                commissionRepository.aggregateByCampaignIds(campaignIds)
        );
        Map<Long, List<RejectedCommission>> rejected = groupRejected(
                commissionRepository.findByCampaignIdInAndStatusOrderByCreatedAtAscIdAsc(
                        campaignIds, CommissionStatus.REFUSEE
                ),
                Commission::getCampaignId
        );
        Map<Long, CampaignBudget> budgets = new HashMap<>();
        campaignBudgetRepository.findAllById(campaignIds)
                .forEach(budget -> budgets.put(budget.getCampaignId(), budget));

        Map<Long, AdvertiserCampaign> result = new HashMap<>();
        for (CampaignDto campaign : campaigns) {
            Long id = campaign.id();
            CampaignBudget budget = budgets.get(id);
            BigDecimal totalBudget = budget == null ? campaign.budget() : budget.getTotalBudget();
            BigDecimal remainingBudget = budget == null ? totalBudget : budget.getRemainingBudget();
            ClickTotals clickTotals = clicks.getOrDefault(id, ClickTotals.ZERO);
            result.put(id, new AdvertiserCampaign(
                    id,
                    clickTotals.billableClicks(),
                    clickTotals.nonBillableClicks(),
                    conversions.getOrDefault(id, 0L),
                    commissionStatusTotals(commissions.get(id)),
                    totalBudget,
                    totalBudget.subtract(remainingBudget),
                    rejected.getOrDefault(id, List.of())
            ));
        }
        return result;
    }

    private static PublisherParticipation emptyPublisherParticipation(Participation participation) {
        return new PublisherParticipation(
                participation.getId(),
                participation.getCampaignId(),
                0L,
                0L,
                0L,
                commissionStatusTotals(null),
                List.of()
        );
    }

    private static AdvertiserCampaign emptyAdvertiserCampaign(CampaignDto campaign) {
        return new AdvertiserCampaign(
                campaign.id(),
                0L,
                0L,
                0L,
                commissionStatusTotals(null),
                campaign.budget(),
                BigDecimal.ZERO,
                List.of()
        );
    }

    private static Map<UUID, ClickTotals> indexParticipationClicks(
            List<ClickRepository.ParticipationClickAggregate> aggregates) {
        Map<UUID, ClickTotals> result = new HashMap<>();
        for (ClickRepository.ParticipationClickAggregate aggregate : aggregates) {
            result.put(aggregate.getParticipationId(), new ClickTotals(
                    valueOrZero(aggregate.getBillableClicks()),
                    valueOrZero(aggregate.getNonBillableClicks())
            ));
        }
        return result;
    }

    private static Map<Long, ClickTotals> indexCampaignClicks(
            List<ClickRepository.CampaignClickAggregate> aggregates) {
        Map<Long, ClickTotals> result = new HashMap<>();
        for (ClickRepository.CampaignClickAggregate aggregate : aggregates) {
            result.put(aggregate.getCampaignId(), new ClickTotals(
                    valueOrZero(aggregate.getBillableClicks()),
                    valueOrZero(aggregate.getNonBillableClicks())
            ));
        }
        return result;
    }

    private static Map<UUID, Long> indexParticipationConversions(
            List<ConversionRepository.ParticipationConversionAggregate> aggregates) {
        Map<UUID, Long> result = new HashMap<>();
        for (ConversionRepository.ParticipationConversionAggregate aggregate : aggregates) {
            result.put(aggregate.getParticipationId(), valueOrZero(aggregate.getConversionCount()));
        }
        return result;
    }

    private static Map<Long, Long> indexCampaignConversions(
            List<ConversionRepository.CampaignConversionAggregate> aggregates) {
        Map<Long, Long> result = new HashMap<>();
        for (ConversionRepository.CampaignConversionAggregate aggregate : aggregates) {
            result.put(aggregate.getCampaignId(), valueOrZero(aggregate.getConversionCount()));
        }
        return result;
    }

    private static Map<UUID, Map<CommissionStatus, CommissionTotals>> indexParticipationCommissions(
            List<CommissionRepository.ParticipationCommissionAggregate> aggregates) {
        Map<UUID, Map<CommissionStatus, CommissionTotals>> result = new HashMap<>();
        for (CommissionRepository.ParticipationCommissionAggregate aggregate : aggregates) {
            result.computeIfAbsent(aggregate.getParticipationId(), ignored -> new EnumMap<>(CommissionStatus.class))
                    .put(aggregate.getStatus(), commissionTotals(aggregate.getCommissionCount(), aggregate.getTotalAmount()));
        }
        return result;
    }

    private static Map<Long, Map<CommissionStatus, CommissionTotals>> indexCampaignCommissions(
            List<CommissionRepository.CampaignCommissionAggregate> aggregates) {
        Map<Long, Map<CommissionStatus, CommissionTotals>> result = new HashMap<>();
        for (CommissionRepository.CampaignCommissionAggregate aggregate : aggregates) {
            result.computeIfAbsent(aggregate.getCampaignId(), ignored -> new EnumMap<>(CommissionStatus.class))
                    .put(aggregate.getStatus(), commissionTotals(aggregate.getCommissionCount(), aggregate.getTotalAmount()));
        }
        return result;
    }

    private static CommissionTotals commissionTotals(Long count, BigDecimal amount) {
        return new CommissionTotals(valueOrZero(count), amount == null ? BigDecimal.ZERO : amount);
    }

    private static List<CommissionStatusTotal> commissionStatusTotals(
            Map<CommissionStatus, CommissionTotals> totalsByStatus) {
        List<CommissionStatusTotal> result = new ArrayList<>(CommissionStatus.values().length);
        for (CommissionStatus status : CommissionStatus.values()) {
            CommissionTotals totals = totalsByStatus == null ? null : totalsByStatus.get(status);
            result.add(new CommissionStatusTotal(
                    status,
                    totals == null ? 0L : totals.count(),
                    totals == null ? BigDecimal.ZERO : totals.amount()
            ));
        }
        return List.copyOf(result);
    }

    private static <K> Map<K, List<RejectedCommission>> groupRejected(
            Collection<Commission> commissions,
            Function<Commission, K> keyExtractor) {
        Map<K, List<RejectedCommission>> result = new HashMap<>();
        for (Commission commission : commissions) {
            result.computeIfAbsent(keyExtractor.apply(commission), ignored -> new ArrayList<>())
                    .add(new RejectedCommission(
                            commission.getId(),
                            commission.getAmount(),
                            commission.getRejectionReason()
                    ));
        }
        result.replaceAll((ignored, values) -> List.copyOf(values));
        return result;
    }

    private static long valueOrZero(Long value) {
        return value == null ? 0L : value;
    }

    private record ClickTotals(long billableClicks, long nonBillableClicks) {
        private static final ClickTotals ZERO = new ClickTotals(0L, 0L);
    }

    private record CommissionTotals(long count, BigDecimal amount) {
    }

    public record CommissionStatusTotal(CommissionStatus status, long count, BigDecimal amount) {
    }

    public record RejectedCommission(UUID commissionId, BigDecimal amount, String reason) {
    }

    public record PublisherParticipation(UUID participationId,
                                         Long campaignId,
                                         long billableClicks,
                                         long nonBillableClicks,
                                         long conversions,
                                         List<CommissionStatusTotal> commissionsByStatus,
                                         List<RejectedCommission> rejectedCommissions) {
    }

    public record AdvertiserCampaign(Long campaignId,
                                     long billableClicks,
                                     long nonBillableClicks,
                                     long conversions,
                                     List<CommissionStatusTotal> commissionsByStatus,
                                     BigDecimal totalBudget,
                                     BigDecimal committedBudget,
                                     List<RejectedCommission> rejectedCommissions) {
    }
}
