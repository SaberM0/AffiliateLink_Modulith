package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Conversion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ConversionRepository extends JpaRepository<Conversion, UUID> {

    Optional<Conversion> findByAdvertiserIdAndOrderId(Long advertiserId, String orderId);
}
