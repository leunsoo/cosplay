package kr.llowa.server.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import kr.llowa.server.support.MySqlTest;
import kr.llowa.server.user.OAuthProvider;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/** A7(만료 토큰 정리), A9(reissue 쿠키 삭제 조건). */
@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
class RefreshTokenLifecycleTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UserRepository userRepository;
    @Autowired
    RefreshTokenRepository refreshTokenRepository;
    @Autowired
    RefreshTokenCleanup cleanup;
    @Autowired
    Clock clock;
    @MockitoSpyBean
    AuthService authService;

    @Test
    void 정리_작업은_만료된_리프레시_토큰만_지운다() {
        User user = userRepository.save(User.newTemp(OAuthProvider.GOOGLE, "cleanup-" + UUID.randomUUID(), null));
        LocalDateTime now = LocalDateTime.now(clock);
        refreshTokenRepository.save(new RefreshToken(user, "a".repeat(64), now.minusDays(20), now.minusDays(1)));
        refreshTokenRepository.save(new RefreshToken(user, "b".repeat(64), now.minusDays(20), now.minusMinutes(1)));
        refreshTokenRepository.save(new RefreshToken(user, "c".repeat(64), now, now.plusDays(14)));

        int deleted = cleanup.deleteExpiredTokens();

        assertThat(deleted).isGreaterThanOrEqualTo(2);
        assertThat(refreshTokenRepository.findByTokenHash("a".repeat(64))).isEmpty();
        assertThat(refreshTokenRepository.findByTokenHash("b".repeat(64))).isEmpty();
        assertThat(refreshTokenRepository.findByTokenHash("c".repeat(64))).isPresent();
    }

    @Test
    void 무효한_리프레시_토큰이면_쿠키를_지운다() throws Exception {
        MockHttpServletResponse res = mockMvc.perform(post("/api/v1/auth/reissue")
                        .cookie(new Cookie("refresh_token", "unknown-token")))
                .andReturn().getResponse();

        assertThat(res.getStatus()).isEqualTo(401);
        assertThat(res.getHeaders(HttpHeaders.SET_COOKIE)).anyMatch(c -> c.startsWith("refresh_token=;")
                && c.contains("Max-Age=0"));
    }

    @Test
    void 예상치_못한_예외는_쿠키를_지우지_않고_전파한다() throws Exception {
        doThrow(new IllegalStateException("db down")).when(authService).reissue("some-token");

        MockHttpServletResponse res = null;
        try {
            res = mockMvc.perform(post("/api/v1/auth/reissue").cookie(new Cookie("refresh_token", "some-token")))
                    .andReturn().getResponse();
        } catch (Exception e) {
            assertThat(e).hasRootCauseInstanceOf(IllegalStateException.class);
        }
        if (res != null) {
            assertThat(res.getStatus()).isEqualTo(500);
            assertThat(res.getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();
        }
    }
}
