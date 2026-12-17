package kr.llowa.server.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param jwtSecret         액세스 토큰 HS256 서명 키(32바이트 이상)
 * @param accessTokenTtl    액세스 토큰 유효 시간
 * @param refreshTokenTtl   리프레시 토큰(쿠키) 유효 시간
 * @param frontendBaseUrl   OAuth 로그인 후 돌려보낼 프론트 주소
 * @param cookie            리프레시 토큰 쿠키 설정. 프론트와 API 도메인이 다르면 SameSite=None, Secure=true 여야 한다.
 * @param devLoginEnabled   OAuth 없이 토큰을 받는 개발용 로그인 허용 여부(local/test 전용, 운영에서는 false)
 */
@ConfigurationProperties("llowa.auth")
public record AuthProperties(String jwtSecret, Duration accessTokenTtl, Duration refreshTokenTtl,
        String frontendBaseUrl, Cookie cookie, boolean devLoginEnabled) {

    public record Cookie(String name, String path, boolean secure, String sameSite, String domain) {
    }
}
