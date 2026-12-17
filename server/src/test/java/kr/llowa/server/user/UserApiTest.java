package kr.llowa.server.user;

import kr.llowa.server.support.MySqlTest;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import kr.llowa.server.support.AuthTestClient;
import kr.llowa.server.support.AuthTestClient.Session;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
class UserApiTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void 내_프로필은_전체_다른_회원은_공개_정보만() throws Exception {
        AuthTestClient client = new AuthTestClient(mockMvc);
        Session me = client.newMember("프로필나");
        Session other = client.newMember("프로필남");

        mockMvc.perform(get("/api/v1/user/" + me.uuid()).header("Authorization", me.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("프로필나"))
                .andExpect(jsonPath("$.data.phone").value("010-1234-5678"))
                .andExpect(jsonPath("$.data.gender").value("WOMAN"));

        mockMvc.perform(get("/api/v1/user/" + other.uuid()).header("Authorization", me.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("프로필남"))
                .andExpect(jsonPath("$.data.phone").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.data.email").value(Matchers.nullValue()));
    }

    @Test
    void 없는_회원은_404() throws Exception {
        Session me = new AuthTestClient(mockMvc).newMember("없는회원조회");
        mockMvc.perform(get("/api/v1/user/no-such-uuid").header("Authorization", me.bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("USER_NOT_FOUND"));
    }

    @Test
    void 프로필_수정과_이미지_삭제() throws Exception {
        Session me = new AuthTestClient(mockMvc).newMember("수정전");
        mockMvc.perform(patch("/api/v1/user").header("Authorization", me.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"uuid":"%s","nickname":"수정후","profileImageUri":"http://img/a.webp",
                                 "introduction":"안녕","socialLink":"https://x.com/me","removeProfileImage":false}
                                """.formatted(me.uuid())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/user/" + me.uuid()).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.nickname").value("수정후"))
                .andExpect(jsonPath("$.data.profileImageUri").value("http://img/a.webp"))
                .andExpect(jsonPath("$.data.socialLink").value("https://x.com/me"))
                .andExpect(jsonPath("$.data.name").value("홍길동"));

        mockMvc.perform(patch("/api/v1/user").header("Authorization", me.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"uuid":"%s","nickname":"수정후","profileImageUri":null,
                                 "introduction":null,"socialLink":null,"removeProfileImage":true}
                                """.formatted(me.uuid())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/user/" + me.uuid()).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.profileImageUri").value(Matchers.nullValue()));
    }

    @Test
    void 다른_회원_프로필은_수정할_수_없다() throws Exception {
        AuthTestClient client = new AuthTestClient(mockMvc);
        Session me = client.newMember("수정공격자");
        Session other = client.newMember("수정피해자");
        mockMvc.perform(patch("/api/v1/user").header("Authorization", me.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"uuid":"%s","nickname":"뺏기","profileImageUri":null,
                                 "introduction":null,"socialLink":null,"removeProfileImage":false}
                                """.formatted(other.uuid())))
                .andExpect(status().isForbidden());
    }
}
