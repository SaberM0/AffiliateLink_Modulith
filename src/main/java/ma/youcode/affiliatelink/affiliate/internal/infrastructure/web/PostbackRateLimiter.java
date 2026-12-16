package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import ma.youcode.affiliatelink.affiliate.internal.application.AffiliateProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Limite les postbacks avec un quota glissant indépendant par advertiser.
 */
@Component
public class PostbackRateLimiter {

    private static final Duration WINDOW = Duration.ofSeconds(60);

    private final int maxRequestsPerMinute;
    private final Clock clock;
    private final ConcurrentMap<Long, Deque<Instant>> requestsByAdvertiser = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanupNanos = new AtomicLong(System.nanoTime() - WINDOW.toNanos());

    @Autowired
    public PostbackRateLimiter(AffiliateProperties properties) {
        this(configuredLimit(properties), Clock.systemUTC());
    }

    PostbackRateLimiter(int maxRequestsPerMinute, Clock clock) {
        if (maxRequestsPerMinute <= 0) {
            throw new IllegalArgumentException("maxRequestsPerMinute doit être strictement positif.");
        }
        this.maxRequestsPerMinute = maxRequestsPerMinute;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    private static int configuredLimit(AffiliateProperties properties) {
        Objects.requireNonNull(properties, "properties");
        Integer configuredLimit = Objects.requireNonNull(properties.getPostback(), "postback")
                .getMaxRequestsPerMinute();
        if (configuredLimit == null) {
            throw new IllegalStateException("La limite de postbacks doit être configurée.");
        }
        return configuredLimit;
    }

    public void checkAndRecord(Long advertiserId) {
        Objects.requireNonNull(advertiserId, "advertiserId");

        AtomicReference<Instant> processedAt = new AtomicReference<>();
        AtomicReference<Duration> retryAfter = new AtomicReference<>();
        requestsByAdvertiser.compute(advertiserId, (id, requests) -> {
            Instant now = clock.instant();
            processedAt.set(now);
            Deque<Instant> recentRequests = requests == null ? new ArrayDeque<>() : requests;
            discardExpired(recentRequests, now);

            if (recentRequests.size() >= maxRequestsPerMinute) {
                Instant oldestRequest = recentRequests.stream().min(Instant::compareTo).orElseThrow();
                retryAfter.set(Duration.between(now, oldestRequest.plus(WINDOW)));
                return recentRequests;
            }

            recentRequests.addLast(now);
            return recentRequests;
        });

        removeExpiredAdvertiserStates(processedAt.get(), advertiserId);

        Duration wait = retryAfter.get();
        if (wait != null) {
            throw new PostbackRateLimitExceededException(wait);
        }
    }

    private void removeExpiredAdvertiserStates(Instant now, Long currentAdvertiserId) {
        long nowNanos = System.nanoTime();
        long previousCleanupNanos = lastCleanupNanos.get();
        if (nowNanos - previousCleanupNanos < WINDOW.toNanos()
                || !lastCleanupNanos.compareAndSet(previousCleanupNanos, nowNanos)) {
            return;
        }

        for (Long advertiserId : requestsByAdvertiser.keySet()) {
            if (!advertiserId.equals(currentAdvertiserId)) {
                requestsByAdvertiser.computeIfPresent(advertiserId, (id, requests) -> {
                    discardExpired(requests, now);
                    return requests.isEmpty() ? null : requests;
                });
            }
        }
    }

    private static void discardExpired(Deque<Instant> requests, Instant now) {
        Instant cutoff = now.minus(WINDOW);
        requests.removeIf(request -> !request.isAfter(cutoff));
    }
}
