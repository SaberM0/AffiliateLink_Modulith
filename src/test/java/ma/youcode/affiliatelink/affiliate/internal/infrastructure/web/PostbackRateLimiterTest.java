package ma.youcode.affiliatelink.affiliate.internal.infrastructure.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PostbackRateLimiterTest {

    private static final Instant START = Instant.parse("2026-12-16T14:00:00Z");
    private static final Long ADVERTISER_ONE = 10L;
    private static final Long ADVERTISER_TWO = 20L;

    private MutableClock clock;
    private PostbackRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START);
        rateLimiter = new PostbackRateLimiter(5, clock);
    }

    @Test
    @DisplayName("Autorise les cinq premières requêtes et refuse la sixième")
    void shouldAllowFiveRequestsAndRejectTheSixth() {
        for (int request = 0; request < 5; request++) {
            rateLimiter.checkAndRecord(ADVERTISER_ONE);
        }

        assertRateLimited(ADVERTISER_ONE, Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("Réautorise une requête dès que la plus ancienne sort de la fenêtre")
    void shouldAllowRequestWhenOldestRequestLeavesTheWindow() {
        for (int request = 0; request < 5; request++) {
            rateLimiter.checkAndRecord(ADVERTISER_ONE);
        }

        clock.advance(Duration.ofSeconds(60));

        rateLimiter.checkAndRecord(ADVERTISER_ONE);
    }

    @Test
    @DisplayName("Maintient des quotas indépendants pour chaque advertiser")
    void shouldKeepAdvertiserQuotasIndependent() {
        for (int request = 0; request < 5; request++) {
            rateLimiter.checkAndRecord(ADVERTISER_ONE);
        }

        assertRateLimited(ADVERTISER_ONE, Duration.ofSeconds(60));
        rateLimiter.checkAndRecord(ADVERTISER_TWO);
    }

    @Test
    @DisplayName("Compte les renvois idempotents comme des requêtes distinctes")
    void shouldCountRepeatedIdempotentRequestsAgainstTheQuota() {
        for (int replay = 0; replay < 5; replay++) {
            rateLimiter.checkAndRecord(ADVERTISER_ONE);
        }

        assertRateLimited(ADVERTISER_ONE, Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("Une requête refusée ne décale pas la prochaine autorisation")
    void shouldNotRecordRejectedRequests() {
        for (int request = 0; request < 5; request++) {
            rateLimiter.checkAndRecord(ADVERTISER_ONE);
        }

        clock.advance(Duration.ofMillis(59_500));
        assertRateLimited(ADVERTISER_ONE, Duration.ofMillis(500));

        clock.advance(Duration.ofMillis(500));
        rateLimiter.checkAndRecord(ADVERTISER_ONE);
    }

    @Test
    @DisplayName("Calcule le délai exact et l'arrondi supérieur de Retry-After")
    void shouldCalculateRetryAfterCorrectly() {
        for (int request = 0; request < 5; request++) {
            rateLimiter.checkAndRecord(ADVERTISER_ONE);
        }
        clock.advance(Duration.ofMillis(1_250));

        assertThatThrownBy(() -> rateLimiter.checkAndRecord(ADVERTISER_ONE))
                .isInstanceOfSatisfying(PostbackRateLimitExceededException.class, exception -> {
                    assertThat(exception.getRetryAfter()).isEqualTo(Duration.ofMillis(58_750));
                    assertThat(exception.getRetryAfterSeconds()).isEqualTo(59);
                });
    }

    @Test
    @DisplayName("Les appels concurrents ne dépassent jamais la limite")
    void shouldNotExceedLimitUnderConcurrentRequests() throws Exception {
        int concurrentRequests = 40;
        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch ready = new CountDownLatch(10);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger admitted = new AtomicInteger();
        List<Future<?>> results = new ArrayList<>();

        try {
            for (int request = 0; request < concurrentRequests; request++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        rateLimiter.checkAndRecord(ADVERTISER_ONE);
                        admitted.incrementAndGet();
                    } catch (PostbackRateLimitExceededException ignored) {
                        // A rejected request is expected once the shared quota is exhausted.
                    }
                    return null;
                }));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<?> result : results) {
                result.get(5, TimeUnit.SECONDS);
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        assertThat(admitted.get()).isEqualTo(5);
        assertRateLimited(ADVERTISER_ONE, Duration.ofSeconds(60));
    }

    @Test
    @DisplayName("Lit l'horloge après l'attente atomique sur le quota de l'advertiser")
    void shouldReadClockAfterWaitingForAdvertiserAtomicOperation() throws Exception {
        BlockingClock blockingClock = new BlockingClock(START);
        PostbackRateLimiter limiter = new PostbackRateLimiter(1, blockingClock);
        limiter.checkAndRecord(ADVERTISER_ONE);

        blockingClock.setInstant(START.plusMillis(59_900));
        blockingClock.blockNextRead();

        CountDownLatch firstFinished = new CountDownLatch(1);
        CountDownLatch secondFinished = new CountDownLatch(1);
        AtomicBoolean firstWasRateLimited = new AtomicBoolean();
        AtomicBoolean secondWasAdmitted = new AtomicBoolean();

        Thread first = new Thread(() -> {
            try {
                limiter.checkAndRecord(ADVERTISER_ONE);
            } catch (PostbackRateLimitExceededException expected) {
                firstWasRateLimited.set(true);
            } finally {
                firstFinished.countDown();
            }
        });
        Thread second = new Thread(() -> {
            try {
                limiter.checkAndRecord(ADVERTISER_ONE);
                secondWasAdmitted.set(true);
            } catch (PostbackRateLimitExceededException ignored) {
                // The second request should be evaluated after the first releases the advertiser key.
            } finally {
                secondFinished.countDown();
            }
        });
        boolean firstStarted = false;
        boolean secondStarted = false;
        boolean interrupted = false;
        Throwable failure = null;

        try {
            first.start();
            firstStarted = true;
            assertThat(blockingClock.awaitBlockedRead()).isTrue();
            second.start();
            secondStarted = true;
            assertThat(awaitBlockedOrFinished(second, secondFinished)).isTrue();
            blockingClock.setInstant(START.plusMillis(60_100));
        } catch (Throwable exception) {
            failure = exception;
            interrupted = exception instanceof InterruptedException;
        } finally {
            failure = attemptCleanup(failure, blockingClock::releaseBlockedRead);
            if (firstStarted) {
                try {
                    interrupted |= joinBounded(first);
                } catch (Throwable cleanupFailure) {
                    failure = addFailure(failure, cleanupFailure);
                }
                failure = attemptCleanup(failure, () -> {
                    if (first.isAlive()) {
                        throw new AssertionError("Le premier thread n'est pas terminé.");
                    }
                });
                failure = attemptCleanup(failure, () -> {
                    if (firstFinished.getCount() != 0) {
                        throw new AssertionError("Le premier thread n'a pas signalé sa fin.");
                    }
                });
            }
            if (secondStarted) {
                try {
                    interrupted |= joinBounded(second);
                } catch (Throwable cleanupFailure) {
                    failure = addFailure(failure, cleanupFailure);
                }
                failure = attemptCleanup(failure, () -> {
                    if (second.isAlive()) {
                        throw new AssertionError("Le second thread n'est pas terminé.");
                    }
                });
                failure = attemptCleanup(failure, () -> {
                    if (secondFinished.getCount() != 0) {
                        throw new AssertionError("Le second thread n'a pas signalé sa fin.");
                    }
                });
            }
            if (interrupted) {
                failure = attemptCleanup(failure, () -> Thread.currentThread().interrupt());
            }
        }

        if (failure instanceof InterruptedException exception) {
            throw exception;
        }
        if (failure instanceof Exception exception) {
            throw exception;
        }
        if (failure instanceof Error error) {
            throw error;
        }
        if (failure != null) {
            throw new AssertionError(failure);
        }

        assertThat(firstWasRateLimited).isTrue();
        assertThat(secondWasAdmitted).isTrue();
    }

    private static Throwable attemptCleanup(Throwable failure, Runnable cleanup) {
        try {
            cleanup.run();
        } catch (Throwable cleanupFailure) {
            return addFailure(failure, cleanupFailure);
        }
        return failure;
    }

    private static Throwable addFailure(Throwable failure, Throwable cleanupFailure) {
        if (failure == null) {
            return cleanupFailure;
        }
        failure.addSuppressed(cleanupFailure);
        return failure;
    }

    private void assertRateLimited(Long advertiserId, Duration expectedRetryAfter) {
        assertThatThrownBy(() -> rateLimiter.checkAndRecord(advertiserId))
                .isInstanceOfSatisfying(PostbackRateLimitExceededException.class, exception ->
                        assertThat(exception.getRetryAfter()).isEqualTo(expectedRetryAfter));
    }

    private static boolean awaitBlockedOrFinished(Thread thread, CountDownLatch finished)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (thread.getState() == Thread.State.BLOCKED) {
                return true;
            }
            if (finished.getCount() == 0) {
                return false;
            }
            Thread.yield();
        }
        return thread.getState() == Thread.State.BLOCKED;
    }

    private static boolean joinBounded(Thread thread) {
        boolean interrupted = false;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (thread.isAlive()) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                thread.interrupt();
                deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
            }

            try {
                TimeUnit.NANOSECONDS.timedJoin(thread, Math.max(1, deadline - System.nanoTime()));
            } catch (InterruptedException exception) {
                interrupted = true;
            }

            if (System.nanoTime() >= deadline && thread.isAlive()) {
                return interrupted;
            }
        }
        return interrupted;
    }

    private static final class BlockingClock extends Clock {

        private final AtomicBoolean blockNextRead = new AtomicBoolean();
        private final CountDownLatch blockedRead = new CountDownLatch(1);
        private final CountDownLatch releaseRead = new CountDownLatch(1);
        private volatile Instant instant;

        private BlockingClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            if (!ZoneOffset.UTC.equals(zone)) {
                throw new UnsupportedOperationException("BlockingClock ne prend en charge que UTC.");
            }
            return this;
        }

        @Override
        public Instant instant() {
            Instant captured = instant;
            if (blockNextRead.compareAndSet(true, false)) {
                blockedRead.countDown();
                try {
                    releaseRead.await();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Lecture d'horloge interrompue.", exception);
                }
            }
            return captured;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }

        private void blockNextRead() {
            blockNextRead.set(true);
        }

        private boolean awaitBlockedRead() throws InterruptedException {
            return blockedRead.await(5, TimeUnit.SECONDS);
        }

        private void releaseBlockedRead() {
            releaseRead.countDown();
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            if (!ZoneOffset.UTC.equals(zone)) {
                throw new UnsupportedOperationException("MutableClock ne prend en charge que UTC.");
            }
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }
    }
}
