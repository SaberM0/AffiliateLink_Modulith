package ma.youcode.affiliatelink.affiliate.internal.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.affiliate")
public class AffiliateProperties {

    private String ipPepper;

    public String getIpPepper() {
        return ipPepper;
    }

    public void setIpPepper(String ipPepper) {
        this.ipPepper = ipPepper;
    }
}
