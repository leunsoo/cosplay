package kr.llowa.server.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** client-id가 비어 있는 제공자는 등록하지 않는다(키 없이도 서버·테스트가 뜨도록). */
@ConfigurationProperties("llowa.oauth")
public record OAuthProperties(Client google, Client kakao) {

    public record Client(String clientId, String clientSecret) {
        boolean configured() {
            return clientId != null && !clientId.isBlank();
        }
    }
}
