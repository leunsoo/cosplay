package kr.llowa.server.auth;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kr.llowa.server.auth.AuthController.AccessTokenResponse;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.user.OAuthProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개발·검증 전용 로그인. 실제 OAuth 없이 "소셜 로그인 성공 직후"와 같은 상태(리프레시 쿠키 발급)를 만든다.
 * llowa.auth.dev-login-enabled=true 일 때만 빈이 생긴다(local 프로필, 테스트). 운영 기본값은 false.
 */
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name = "llowa.auth.dev-login-enabled", havingValue = "true")
public class DevLoginController {

    private final AuthService authService;
    private final RefreshTokenCookies cookies;

    @PostMapping("/api/v1/auth/dev-login")
    public ApiResponse<AccessTokenResponse> devLogin(@Valid @RequestBody DevLoginRequest req,
            HttpServletResponse response) {
        String refresh = authService.loginWithOAuth(OAuthProvider.DEV, req.providerId(), null);
        AuthService.Tokens tokens = authService.reissue(refresh);
        cookies.write(response, tokens.refreshToken());
        return ApiResponse.success(new AccessTokenResponse(tokens.accessToken()));
    }

    public record DevLoginRequest(@NotBlank @Size(max = 100) String providerId) {
    }
}
