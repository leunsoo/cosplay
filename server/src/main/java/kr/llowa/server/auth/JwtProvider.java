package kr.llowa.server.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import kr.llowa.server.user.Role;
import org.springframework.stereotype.Component;

/**
 * 프론트 src/shared/auth/jwt.ts 가 읽는 클레임: uuid, role("ROLE_MEMBER" 형태), iat, exp.
 */
@Component
public class JwtProvider {

    private final SecretKey key;
    private final AuthProperties props;
    private final Clock clock;

    public JwtProvider(AuthProperties props, Clock clock) {
        this.key = Keys.hmacShaKeyFor(props.jwtSecret().getBytes(StandardCharsets.UTF_8));
        this.props = props;
        this.clock = clock;
    }

    public String createAccessToken(String uuid, Role role) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(uuid)
                .claim("uuid", uuid)
                .claim("role", role.authority())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(props.accessTokenTtl())))
                .signWith(key)
                .compact();
    }

    public Optional<AuthUser> parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String role = claims.get("role", String.class);
            return Optional.of(new AuthUser(claims.get("uuid", String.class),
                    Role.valueOf(role.substring("ROLE_".length()))));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }
}
