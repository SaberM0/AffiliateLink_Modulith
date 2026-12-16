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
    private final Postback postback = new Postback();

    public String getIpPepper() {
        return ipPepper;
    }

    public void setIpPepper(String ipPepper) {
        this.ipPepper = ipPepper;
    }

    public Postback getPostback() {
        return postback;
    }

    public static class Postback {

        private Integer maxRequestsPerMinute;

        public Integer getMaxRequestsPerMinute() {
            return maxRequestsPerMinute;
        }

        public void setMaxRequestsPerMinute(Integer maxRequestsPerMinute) {
            this.maxRequestsPerMinute = maxRequestsPerMinute;
        }
    }
}
