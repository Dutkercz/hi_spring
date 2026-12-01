package dutkercz.hi_backend.controller;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;

@SpringBootTest
@ActiveProfiles("mysql")
@TestPropertySource(properties = {
        "mailsender.api-key=test-placeholder",
        "mailsender.domain=example.test",
        "mailsender.recovery-url=https://example.test/recover/"
})
public abstract class DefaultAbstractContainerTest {

    @ServiceConnection
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
            .withUsername("root")
            .withPassword("root")
            .withDatabaseName("test");

    private static final GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    static {
        mysql.start();
        redis.start();
    }

    @DynamicPropertySource
    static void configureRedis(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.url", DefaultAbstractContainerTest::redisUrl);
        registry.add("redis-url-port", DefaultAbstractContainerTest::redisUrl);
    }

    private static String redisUrl() {
        return "redis://%s:%d".formatted(redis.getHost(), redis.getMappedPort(6379));
    }
}
