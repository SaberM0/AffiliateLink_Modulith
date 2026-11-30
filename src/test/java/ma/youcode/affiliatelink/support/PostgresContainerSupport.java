package ma.youcode.affiliatelink.support;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;

@SuppressWarnings("resource")
public abstract class PostgresContainerSupport {

    // 1. @ServiceConnection wires the DB URL, User, and Password automatically
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("affiliatelink_modulith")
            .withUsername("affiliatelink")
            .withPassword("affiliatelink")
            .waitingFor(Wait.forListeningPort()); // Ensures the DB is fully ready

    // 2. Since we removed @Testcontainers, we MUST start it manually here.
    // This runs exactly once when the first test class loads.
    static {
        POSTGRES.start();
    }

    // 3. Extra safety: Tell HikariCP to retire connections quickly so it doesn't 
    // hold onto dead connections between test classes.
    @DynamicPropertySource
    static void registerHikariProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.hikari.max-lifetime", () -> 10000);
    }
}