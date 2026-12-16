package kr.llowa.server.auth;

import kr.llowa.server.support.MySqlTest;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import kr.llowa.server.user.OAuthProvider;
import kr.llowa.server.user.Role;
import kr.llowa.server.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

/** 실제 구글/카카오 왕복 없이, 제공자가 돌려준 사용자 정보로 성공 처리 이후 동작을 검증한다. */
@MySqlTest
@SpringBootTest
class OAuthLoginSuccessHandlerTest {

    @Autowired
    OAuthLoginSuccessHandler handler;

    @Autowired
    UserRepository userRepository;

    @Test
    void 카카오_로그인_성공시_TEMP_회원을_만들고_쿠키와_함께_프론트_콜백으로_보낸다() throws Exception {
        var principal = new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("OAUTH2_USER")),
                Map.of("id", 4242L, "kakao_account", Map.of("email", "kakao@example.com")), "id");
        var auth = new OAuth2AuthenticationToken(principal, principal.getAuthorities(), "kakao-user");
        MockHttpServletResponse res = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(new MockHttpServletRequest(), res, auth);

        assertThat(res.getRedirectedUrl()).isEqualTo("http://localhost:3000/auth/callback");
        assertThat(res.getHeader("Set-Cookie")).startsWith("refresh_token=").contains("HttpOnly");
        var user = userRepository.findByProviderAndProviderId(OAuthProvider.KAKAO, "4242").orElseThrow();
        assertThat(user.getRole()).isEqualTo(Role.TEMP);
        assertThat(user.getEmail()).isEqualTo("kakao@example.com");
    }

    @Test
    void 구글은_sub를_고유_ID로_쓴다() {
        var attrs = OAuthAttributes.of("google-user", Map.of("sub", "g-123", "email", "g@example.com"));
        assertThat(attrs).isEqualTo(new OAuthAttributes(OAuthProvider.GOOGLE, "g-123", "g@example.com"));
    }

    @Test
    void 카카오_이메일_동의가_없어도_로그인된다() {
        var attrs = OAuthAttributes.of("kakao-user", Map.of("id", 7L));
        assertThat(attrs).isEqualTo(new OAuthAttributes(OAuthProvider.KAKAO, "7", null));
    }
}
