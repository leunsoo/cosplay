package kr.llowa.server.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/**
 * 소셜 로그인 성공 → 리프레시 쿠키 발급 → 프론트 /auth/callback 으로 이동.
 * 프론트 AuthProvider가 곧바로 /auth/reissue 를 호출해 액세스 토큰을 받고, role이 temp면 회원가입 화면으로 보낸다.
 * 이동할 next 경로는 프론트가 sessionStorage에 따로 저장해 두므로 서버는 넘기지 않는다(오픈 리다이렉트 방지).
 */
@Component
@RequiredArgsConstructor
public class OAuthLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final AuthService authService;
    private final RefreshTokenCookies cookies;
    private final AuthProperties props;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
        OAuthAttributes attrs = OAuthAttributes.of(token.getAuthorizedClientRegistrationId(),
                token.getPrincipal().getAttributes());
        String refresh = authService.loginWithOAuth(attrs.provider(), attrs.providerId(), attrs.email());
        cookies.write(response, refresh);
        // OAuth 인가 요청 저장에만 쓴 세션은 더 필요 없다.
        var session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        response.sendRedirect(props.frontendBaseUrl() + "/auth/callback");
    }
}
