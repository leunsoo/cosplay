package kr.llowa.server.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.user.OAuthProvider;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserDtos.RegisterRequest;
import kr.llowa.server.user.UserRepository;
import kr.llowa.server.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 토큰 정책
 * - 액세스 토큰: JWT, 응답 body로 전달 → 프론트 메모리(Zustand)에 보관
 * - 리프레시 토큰: 랜덤 문자열, HttpOnly 쿠키로 전달, DB에는 해시만 저장, 재발급 때마다 회전
 * - 이미 쓰인(회전된) 리프레시 토큰이 다시 들어오면 탈취로 보고 그 회원의 모든 세션을 끊는다는 정책은
 *   토큰 패밀리 추적이 필요해 이번 단계에서는 넣지 않았다(README "남은 과제" 참고).
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final UserService userService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProvider jwtProvider;
    private final AuthProperties props;
    private final Clock clock;

    /** 소셜 로그인 성공: 처음 보는 계정이면 TEMP 회원을 만들고, 리프레시 토큰 원문을 돌려준다. */
    @Transactional
    public String loginWithOAuth(OAuthProvider provider, String providerId, String email) {
        User user = userRepository.findByProviderAndProviderId(provider, providerId)
                .filter(u -> !u.isDeleted())
                .orElseGet(() -> userRepository.save(User.newTemp(provider, providerId, email)));
        return issueRefreshToken(user);
    }

    @Transactional
    public Tokens reissue(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        String hash = hash(rawRefreshToken);
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN));
        // 동시에 두 요청이 같은 토큰으로 재발급하면 한쪽만 삭제에 성공한다.
        if (refreshTokenRepository.deleteByTokenHash(hash) == 0) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        User user = token.getUser();
        if (token.getExpiresAt().isBefore(LocalDateTime.now(clock)) || user.isDeleted()) {
            throw new BusinessException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        return new Tokens(jwtProvider.createAccessToken(user.getUuid(), user.getRole()), issueRefreshToken(user));
    }

    /** TEMP → MEMBER. 역할이 바뀌었으니 새 액세스 토큰을 준다(리프레시 토큰은 재발급 시 DB의 역할을 다시 읽으므로 그대로 둔다). */
    @Transactional
    public String register(String uuid, RegisterRequest req) {
        User user = userService.register(uuid, req);
        return jwtProvider.createAccessToken(user.getUuid(), user.getRole());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenRepository.deleteByTokenHash(hash(rawRefreshToken));
        }
    }

    @Transactional
    public void unregister(String requesterUuid, String targetUuid) {
        User user = userService.withdraw(requesterUuid, targetUuid);
        refreshTokenRepository.deleteAllByUser(user);
    }

    private String issueRefreshToken(User user) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        LocalDateTime now = LocalDateTime.now(clock);
        refreshTokenRepository.save(new RefreshToken(user, hash(raw), now, now.plus(props.refreshTokenTtl())));
        return raw;
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record Tokens(String accessToken, String refreshToken) {
    }
}
