package kr.llowa.server.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Arrays;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.user.UserDtos.RegisterRequest;
import kr.llowa.server.user.UserDtos.UnregisterRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 프론트: reissue-token.ts, register-user.ts, logout.ts, delete-my-account.ts */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenCookies cookies;

    @PostMapping("/reissue")
    public ApiResponse<AccessTokenResponse> reissue(HttpServletRequest request, HttpServletResponse response) {
        try {
            AuthService.Tokens tokens = authService.reissue(readCookie(request));
            cookies.write(response, tokens.refreshToken());
            return ApiResponse.success(new AccessTokenResponse(tokens.accessToken()));
        } catch (BusinessException e) {
            // 리프레시 토큰이 무효인 경우에만 쿠키를 지운다. 그 밖의 예외(DB 장애 등)는 쿠키를 건드리지 않고 전파한다.
            cookies.clear(response);
            throw e;
        }
    }

    @PostMapping("/register")
    public ApiResponse<AccessTokenResponse> register(@AuthenticationPrincipal AuthUser me,
            @Valid @RequestBody RegisterRequest req) {
        return ApiResponse.success(new AccessTokenResponse(authService.register(me.uuid(), req)));
    }

    @DeleteMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(readCookie(request));
        cookies.clear(response);
        return ApiResponse.success(null);
    }

    @PostMapping("/unregister")
    public ApiResponse<Void> unregister(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody UnregisterRequest req,
            HttpServletResponse response) {
        authService.unregister(me.uuid(), req.uuid());
        cookies.clear(response);
        return ApiResponse.success(null);
    }

    private String readCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        return Arrays.stream(request.getCookies())
                .filter(c -> c.getName().equals(cookies.name()))
                .map(jakarta.servlet.http.Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    public record AccessTokenResponse(String accessToken) {
    }
}
