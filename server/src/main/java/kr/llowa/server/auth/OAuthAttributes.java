package kr.llowa.server.auth;

import java.util.Map;
import kr.llowa.server.user.OAuthProvider;

/** 제공자별 사용자 정보 응답에서 (제공자, 고유 ID, 이메일)만 뽑는다. */
public record OAuthAttributes(OAuthProvider provider, String providerId, String email) {

    @SuppressWarnings("unchecked")
    public static OAuthAttributes of(String registrationId, Map<String, Object> attrs) {
        return switch (registrationId) {
            case "google-user" -> new OAuthAttributes(OAuthProvider.GOOGLE,
                    String.valueOf(attrs.get("sub")), (String) attrs.get("email"));
            case "kakao-user" -> {
                Object account = attrs.get("kakao_account");
                String email = account instanceof Map<?, ?> m ? (String) ((Map<String, Object>) m).get("email") : null;
                yield new OAuthAttributes(OAuthProvider.KAKAO, String.valueOf(attrs.get("id")), email);
            }
            default -> throw new IllegalArgumentException("지원하지 않는 OAuth 등록: " + registrationId);
        };
    }
}
