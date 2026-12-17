package kr.llowa.server.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/** 테스트에서 dev-login → (회원가입) 까지의 공통 절차. */
public class AuthTestClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final MockMvc mockMvc;

    public AuthTestClient(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    public record Session(String accessToken, Cookie refreshCookie, String uuid, String role) {
        public String bearer() {
            return "Bearer " + accessToken;
        }
    }

    public Session devLogin(String providerId) throws Exception {
        MockHttpServletResponse res = mockMvc.perform(post("/api/v1/auth/dev-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerId\":\"" + providerId + "\"}"))
                .andReturn().getResponse();
        return toSession(res, res.getCookie("refresh_token"));
    }

    public Session newTemp() throws Exception {
        return devLogin("dev-" + UUID.randomUUID());
    }

    public Session newMember(String nickname) throws Exception {
        Session temp = newTemp();
        MockHttpServletResponse res = mockMvc.perform(post("/api/v1/auth/register")
                        .header("Authorization", temp.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(nickname)))
                .andReturn().getResponse();
        return toSession(res, temp.refreshCookie());
    }

    public static String registerBody(String nickname) {
        return """
                {"nickname":"%s","name":"홍길동","gender":"WOMAN","phone":"010-1234-5678",
                 "birthDate":"2000-01-01","email":"tester@example.com","profileImageUri":"",
                 "introduction":"코스프레 좋아해요","removeProfileImage":false}
                """.formatted(nickname);
    }

    public static JsonNode jwtPayload(String token) throws Exception {
        String payload = token.split("\\.")[1];
        return MAPPER.readTree(new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8));
    }

    private Session toSession(MockHttpServletResponse res, Cookie cookie) throws Exception {
        if (res.getStatus() != 200) {
            throw new IllegalStateException("status " + res.getStatus() + ": " + res.getContentAsString());
        }
        String token = MAPPER.readTree(res.getContentAsString(StandardCharsets.UTF_8))
                .at("/data/accessToken").asText();
        JsonNode payload = jwtPayload(token);
        return new Session(token, cookie, payload.get("uuid").asText(), payload.get("role").asText());
    }
}
