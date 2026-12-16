package kr.llowa.server.common;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 행사 진행 상태(예정/진행 중/종료)는 "오늘 날짜"에 따라 달라진다.
 * Clock을 빈으로 두어 테스트에서 날짜를 고정할 수 있게 한다.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
