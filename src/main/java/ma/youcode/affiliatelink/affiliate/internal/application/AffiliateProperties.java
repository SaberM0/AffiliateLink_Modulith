package ma.youcode.affiliatelink.affiliate.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Propriétés de configuration du module affiliate.
 */
@Component
@ConfigurationProperties(prefix = "app.affiliate")
public class AffiliateProperties {

    private String ipPepper = "default-pepper";

    public String getIpPepper() {
        return ipPepper;
    }

    public void setIpPepper(String ipPepper) {
        this.ipPepper = ipPepper;
    }
}
