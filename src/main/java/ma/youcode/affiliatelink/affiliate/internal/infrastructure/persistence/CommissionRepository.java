package ma.youcode.affiliatelink.affiliate.internal.infrastructure.persistence;

import ma.youcode.affiliatelink.affiliate.internal.domain.Commission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CommissionRepository extends JpaRepository<Commission, UUID> {

    Optional<Commission> findByConversionId(UUID conversionId);
}
