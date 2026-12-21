package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import java.time.Duration;
import java.util.Objects;

/**
 * Signale qu'un advertiser a dépassé son quota de postbacks.
 */
public class PostbackRateLimitExceededException extends RuntimeException {

    private final Duration retryAfter;

    public PostbackRateLimitExceededException(Duration retryAfter) {
        super("La limite de déclarations par minute est atteinte.");
        this.retryAfter = Objects.requireNonNull(retryAfter, "retryAfter");
        if (retryAfter.isZero() || retryAfter.isNegative()) {
            throw new IllegalArgumentException("retryAfter doit être strictement positif.");
        }
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }

    public long getRetryAfterSeconds() {
        return Math.max(1, retryAfter.getSeconds() + (retryAfter.getNano() > 0 ? 1 : 0));
    }
}
