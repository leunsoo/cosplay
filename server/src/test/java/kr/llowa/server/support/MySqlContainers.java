package kr.llowa.server.support;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;

/**
 * 모든 통합 테스트가 공유하는 MySQL 8.4 컨테이너(static 하나). 컨텍스트가 여러 개여도 컨테이너는 JVM당 한 번만 뜬다.
 * 운영과 같은 시간대(Asia/Seoul)로 맞춘다.
 */
public final class MySqlContainers {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withEnv("TZ", "Asia/Seoul")
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci");

    private MySqlContainers() {
    }
}
