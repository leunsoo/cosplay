package kr.llowa.server.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import kr.llowa.server.user.Role;
import org.junit.jupiter.api.Test;

class JwtProviderTest {

    static final AuthProperties PROPS = new AuthProperties("unit-test-secret-0123456789abcdef0123456789",
            Duration.ofMinutes(30), Duration.ofDays(14), "http://localhost:3000", null, false);
    static final Instant NOW = Instant.parse("2026-12-16T03:00:00Z");

    @Test
    void 발급한_토큰을_다시_읽을_수_있다() {
        JwtProvider jwt = new JwtProvider(PROPS, Clock.fixed(NOW, ZoneId.of("UTC")));
        String token = jwt.createAccessToken("u-1", Role.MEMBER);
        assertThat(jwt.parse(token)).contains(new AuthUser("u-1", Role.MEMBER));
    }

    @Test
    void 만료된_토큰은_거절한다() {
        String token = new JwtProvider(PROPS, Clock.fixed(NOW, ZoneId.of("UTC"))).createAccessToken("u-1", Role.MEMBER);
        JwtProvider later = new JwtProvider(PROPS, Clock.fixed(NOW.plus(Duration.ofMinutes(31)), ZoneId.of("UTC")));
        assertThat(later.parse(token)).isEmpty();
    }

    @Test
    void 다른_키로_서명한_토큰은_거절한다() {
        AuthProperties other = new AuthProperties("another-secret-0123456789abcdef0123456789ab",
                Duration.ofMinutes(30), Duration.ofDays(14), "", null, false);
        String forged = new JwtProvider(other, Clock.fixed(NOW, ZoneId.of("UTC"))).createAccessToken("u-1", Role.ADMIN);
        assertThat(new JwtProvider(PROPS, Clock.fixed(NOW, ZoneId.of("UTC"))).parse(forged)).isEmpty();
    }
}
