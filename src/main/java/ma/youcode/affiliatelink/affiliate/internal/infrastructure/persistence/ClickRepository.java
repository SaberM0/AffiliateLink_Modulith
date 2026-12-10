package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Click;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ClickRepository extends JpaRepository<Click, UUID> {

    Optional<Click> findByClickId(UUID clickId);

    Optional<Click> findFirstByParticipationIdAndIpHashAndCreatedAtAfter(
            UUID participationId,
            String ipHash,
            Instant createdAt
    );

    Click save(Click click);
}
