package kr.llowa.server.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.common.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * 인가 규칙
 * - 공개: 행사·배너·공지·상품·판매자·모임 조회, 토큰 재발급·로그아웃, 업로드 파일 PUT/GET(서명으로 보호), OAuth 경로
 * - TEMP(소셜 로그인만 한 상태): 회원가입, 프로필 이미지 업로드 URL
 * - MEMBER: 그 밖의 /api/** 전부
 */
@Configuration
@EnableConfigurationProperties({AuthProperties.class, OAuthProperties.class,
        kr.llowa.server.storage.StorageProperties.class})
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtProvider jwtProvider,
            OAuthLoginSuccessHandler successHandler, AuthProperties authProps,
            OAuthProperties oauthProps, ObjectMapper objectMapper) throws Exception {
        Optional<InMemoryClientRegistrationRepository> oauthClients = OAuthClientConfig.registrations(oauthProps);
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/events/**", "/api/v1/banners/**",
                                "/api/v1/notices/**", "/api/v1/files/**", "/api/v1/products/**",
                                "/api/v1/sellers/**", "/api/v1/meetups/**", "/api/v1/qna-posts/**").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/files/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/v1/auth/reissue", "/api/v1/auth/logout", "/api/v1/auth/dev-login")
                        .permitAll()
                        .requestMatchers("/oauth2/**", "/login/oauth2/**", "/error").permitAll()
                        // WebSocket(SockJS) 핸드셰이크. 인증은 STOMP CONNECT 프레임에서 StompAuthInterceptor가 한다
                        .requestMatchers("/ws/**").permitAll()
                        .requestMatchers("/api/v1/auth/register").hasRole("TEMP")
                        .requestMatchers("/api/v1/user/profile-image-upload-url").hasAnyRole("TEMP", "MEMBER", "ADMIN")
                        .requestMatchers("/api/**").hasAnyRole("MEMBER", "ADMIN")
                        .anyRequest().denyAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                writeError(res, objectMapper, ErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, ex) -> writeError(res, objectMapper, ErrorCode.FORBIDDEN)))
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class);

        if (oauthClients.isPresent()) {
            var repo = oauthClients.get();
            var defaultResolver = new DefaultOAuth2AuthorizationRequestResolver(repo,
                    OAuth2AuthorizationRequestRedirectFilter.DEFAULT_AUTHORIZATION_REQUEST_BASE_URI);
            // 키가 설정되지 않은 제공자(예: 카카오 키 없이 구글만 켠 경우)는 500 대신 404로 응답하게 한다
            OAuth2AuthorizationRequestResolver resolver = new OAuth2AuthorizationRequestResolver() {
                @Override
                public OAuth2AuthorizationRequest resolve(jakarta.servlet.http.HttpServletRequest request) {
                    try {
                        return defaultResolver.resolve(request);
                    } catch (IllegalArgumentException e) { // InvalidClientRegistrationIdException(비공개 클래스)
                        return null;
                    }
                }

                @Override
                public OAuth2AuthorizationRequest resolve(jakarta.servlet.http.HttpServletRequest request,
                        String registrationId) {
                    try {
                        return defaultResolver.resolve(request, registrationId);
                    } catch (IllegalArgumentException e) { // InvalidClientRegistrationIdException(비공개 클래스)
                        return null;
                    }
                }
            };
            http.oauth2Login(o -> o
                    .clientRegistrationRepository(repo)
                    .authorizationEndpoint(a -> a.authorizationRequestResolver(resolver))
                    .successHandler(successHandler)
                    .failureHandler((req, res, ex) ->
                            res.sendRedirect(authProps.frontendBaseUrl() + "/login?error=oauth")));
        }
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${llowa.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        source.registerCorsConfiguration("/ws/**", config);
        return source;
    }

    private static void writeError(HttpServletResponse res, ObjectMapper objectMapper, ErrorCode code)
            throws IOException {
        res.setStatus(code.getStatus().value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(res.getWriter(), ApiResponse.error(code, null));
    }
}
