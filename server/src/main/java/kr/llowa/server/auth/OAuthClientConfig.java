package kr.llowa.server.auth;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

/**
 * 프론트 login-redirect-strategy.ts 의 인가 경로(/oauth2/authorization/{google-user|kakao-user})에 맞춘 등록 ID를 쓴다.
 * X(트위터) 로그인 버튼도 프론트에 있지만, X OAuth 2.0은 앱 승인이 별도로 필요해 이번 단계에서는 등록하지 않았다.
 */
final class OAuthClientConfig {

    private OAuthClientConfig() {
    }

    static final String REDIRECT_URI = "{baseUrl}/login/oauth2/code/{registrationId}";

    static Optional<InMemoryClientRegistrationRepository> registrations(OAuthProperties props) {
        List<ClientRegistration> registrations = new ArrayList<>();
        if (props.google() != null && props.google().configured()) {
            registrations.add(CommonOAuth2Provider.GOOGLE.getBuilder("google-user")
                    .clientId(props.google().clientId())
                    .clientSecret(props.google().clientSecret())
                    .redirectUri(REDIRECT_URI)
                    .scope("openid", "email")
                    .build());
        }
        if (props.kakao() != null && props.kakao().configured()) {
            registrations.add(ClientRegistration.withRegistrationId("kakao-user")
                    .clientId(props.kakao().clientId())
                    .clientSecret(props.kakao().clientSecret())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri(REDIRECT_URI)
                    .scope("account_email")
                    .authorizationUri("https://kauth.kakao.com/oauth/authorize")
                    .tokenUri("https://kauth.kakao.com/oauth/token")
                    .userInfoUri("https://kapi.kakao.com/v2/user/me")
                    .userNameAttributeName("id")
                    .clientName("Kakao")
                    .build());
        }
        return registrations.isEmpty() ? Optional.empty()
                : Optional.of(new InMemoryClientRegistrationRepository(registrations));
    }
}
