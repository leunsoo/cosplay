package kr.llowa.server.auth;

import kr.llowa.server.support.MySqlTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import kr.llowa.server.support.AuthTestClient;
import kr.llowa.server.support.AuthTestClient.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTest {

    @Autowired
    MockMvc mockMvc;

    AuthTestClient client;

    @BeforeEach
    void setUp() {
        client = new AuthTestClient(mockMvc);
    }

    @Test
    void 첫_소셜_로그인은_TEMP_토큰과_HttpOnly_리프레시_쿠키를_준다() throws Exception {
        MockHttpServletResponse res = mockMvc.perform(post("/api/v1/auth/dev-login")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"providerId\":\"first-login\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        Cookie cookie = res.getCookie("refresh_token");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth");
        var payload = AuthTestClient.jwtPayload(
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(res.getContentAsString())
                        .at("/data/accessToken").asText());
        assertThat(payload.get("role").asText()).isEqualTo("ROLE_TEMP");
        assertThat(payload.get("uuid").asText()).hasSize(36);
        assertThat(payload.get("exp").asLong() - payload.get("iat").asLong()).isEqualTo(30 * 60);
    }

    @Test
    void 같은_소셜_계정으로_다시_로그인하면_같은_회원이다() throws Exception {
        Session a = client.devLogin("same-account");
        Session b = client.devLogin("same-account");
        assertThat(b.uuid()).isEqualTo(a.uuid());
    }

    @Test
    void 회원가입하면_MEMBER_토큰을_받고_다시_가입할_수_없다() throws Exception {
        Session temp = client.newTemp();
        String body = mockMvc.perform(post("/api/v1/auth/register").header("Authorization", temp.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(AuthTestClient.registerBody("가입테스트")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).at("/data/accessToken").asText();
        assertThat(AuthTestClient.jwtPayload(token).get("role").asText()).isEqualTo("ROLE_MEMBER");

        mockMvc.perform(post("/api/v1/auth/register").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(AuthTestClient.registerBody("가입테스트2")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void 회원가입_후_재발급하면_MEMBER_역할이_유지된다() throws Exception {
        Session member = client.newMember("재발급유지");
        MockHttpServletResponse res = mockMvc.perform(post("/api/v1/auth/reissue").cookie(member.refreshCookie()))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = new com.fasterxml.jackson.databind.ObjectMapper().readTree(res.getContentAsString())
                .at("/data/accessToken").asText();
        assertThat(AuthTestClient.jwtPayload(token).get("role").asText()).isEqualTo("ROLE_MEMBER");
    }

    @Test
    void 닉네임이_겹치면_409() throws Exception {
        client.newMember("중복닉");
        Session temp = client.newTemp();
        mockMvc.perform(post("/api/v1/auth/register").header("Authorization", temp.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(AuthTestClient.registerBody("중복닉")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_NICKNAME"));
    }

    @Test
    void 필수값이_빠진_회원가입은_400() throws Exception {
        Session temp = client.newTemp();
        mockMvc.perform(post("/api/v1/auth/register").header("Authorization", temp.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void 재발급하면_리프레시_토큰이_회전되고_이전_토큰은_거절된다() throws Exception {
        Session s = client.newTemp();
        MockHttpServletResponse res = mockMvc.perform(post("/api/v1/auth/reissue").cookie(s.refreshCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isString())
                .andReturn().getResponse();
        Cookie rotated = res.getCookie("refresh_token");
        assertThat(rotated.getValue()).isNotEqualTo(s.refreshCookie().getValue());

        mockMvc.perform(post("/api/v1/auth/reissue").cookie(s.refreshCookie()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_REFRESH_TOKEN"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));

        mockMvc.perform(post("/api/v1/auth/reissue").cookie(rotated)).andExpect(status().isOk());
    }

    @Test
    void 쿠키_없이_재발급하면_401() throws Exception {
        mockMvc.perform(post("/api/v1/auth/reissue"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    void 토큰_없이_보호된_API를_부르면_401_JSON() throws Exception {
        mockMvc.perform(get("/api/v1/user/anything"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/v1/user/anything").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void TEMP는_회원_전용_API에_접근할_수_없다() throws Exception {
        Session temp = client.newTemp();
        mockMvc.perform(get("/api/v1/user/" + temp.uuid()).header("Authorization", temp.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void 로그아웃하면_쿠키가_지워지고_그_리프레시_토큰은_더_못_쓴다() throws Exception {
        Session s = client.newMember("로그아웃");
        mockMvc.perform(delete("/api/v1/auth/logout").cookie(s.refreshCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
        mockMvc.perform(post("/api/v1/auth/reissue").cookie(s.refreshCookie()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 탈퇴하면_개인정보가_지워지고_같은_소셜_계정은_새_회원이_된다() throws Exception {
        Session before = client.devLogin("withdraw-account");
        mockMvc.perform(post("/api/v1/auth/register").header("Authorization", before.bearer())
                .contentType(MediaType.APPLICATION_JSON).content(AuthTestClient.registerBody("탈퇴할회원")))
                .andExpect(status().isOk());
        Session member = new AuthTestClient(mockMvc).devLogin("withdraw-account");

        mockMvc.perform(post("/api/v1/auth/unregister").header("Authorization", member.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"uuid\":\"" + member.uuid() + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/reissue").cookie(member.refreshCookie()))
                .andExpect(status().isUnauthorized());
        Session after = client.devLogin("withdraw-account");
        assertThat(after.uuid()).isNotEqualTo(member.uuid());
        assertThat(after.role()).isEqualTo("ROLE_TEMP");
        // 탈퇴 회원의 닉네임은 비워져 다시 쓸 수 있다
        mockMvc.perform(post("/api/v1/auth/register").header("Authorization", after.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(AuthTestClient.registerBody("탈퇴할회원")))
                .andExpect(status().isOk());
    }

    @Test
    void 다른_회원은_탈퇴시킬_수_없다() throws Exception {
        Session a = client.newMember("탈퇴A");
        Session b = client.newMember("탈퇴B");
        mockMvc.perform(post("/api/v1/auth/unregister").header("Authorization", a.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"uuid\":\"" + b.uuid() + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void 공개_API는_토큰_없이도_된다() throws Exception {
        mockMvc.perform(get("/api/v1/banners")).andExpect(status().isOk());
    }

    @Test
    void 구글_로그인_시작_경로는_구글_인가_페이지로_보낸다() throws Exception {
        mockMvc.perform(get("/oauth2/authorization/google-user"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.startsWith("https://accounts.google.com/o/oauth2/v2/auth")))
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString(
                        "redirect_uri=http://localhost/login/oauth2/code/google-user")));
    }

    @Test
    void CORS_허용_도메인은_쿠키를_포함한_요청이_허용된다() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .options("/api/v1/auth/reissue")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .options("/api/v1/auth/reissue")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void OAuth_키가_없는_제공자의_로그인_경로는_404() throws Exception {
        mockMvc.perform(get("/oauth2/authorization/kakao-user"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }
}
