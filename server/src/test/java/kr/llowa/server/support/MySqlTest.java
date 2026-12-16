package kr.llowa.server.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.test.context.ActiveProfiles;

/** 통합 테스트 공통 설정: test 프로필(application-test.yml) + 공유 MySQL 컨테이너. @SpringBootTest 와 함께 쓴다. */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ActiveProfiles("test")
@ImportTestcontainers(MySqlContainers.class)
public @interface MySqlTest {
}
