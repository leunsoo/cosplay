package kr.llowa.server.auth;

import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenCookies {

    private final AuthProperties props;

    public RefreshTokenCookies(AuthProperties props) {
        this.props = props;
    }

    public String name() {
        return props.cookie().name();
    }

    public void write(HttpServletResponse response, String rawToken) {
        response.addHeader(HttpHeaders.SET_COOKIE, build(rawToken, props.refreshTokenTtl()).toString());
    }

    public void clear(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, build("", Duration.ZERO).toString());
    }

    private ResponseCookie build(String value, Duration maxAge) {
        AuthProperties.Cookie c = props.cookie();
        var builder = ResponseCookie.from(c.name(), value)
                .httpOnly(true)
                .secure(c.secure())
                .sameSite(c.sameSite())
                .path(c.path())
                .maxAge(maxAge);
        if (c.domain() != null && !c.domain().isBlank()) {
            builder.domain(c.domain());
        }
        return builder.build();
    }
}
