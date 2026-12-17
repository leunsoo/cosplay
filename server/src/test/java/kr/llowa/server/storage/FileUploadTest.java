package kr.llowa.server.storage;

import kr.llowa.server.support.MySqlTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import kr.llowa.server.support.AuthTestClient;
import kr.llowa.server.support.AuthTestClient.Session;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
class FileUploadTest {

    @Autowired
    MockMvc mockMvc;

    private JsonNode issue(Session s) throws Exception {
        String body = mockMvc.perform(post("/api/v1/user/profile-image-upload-url")
                        .header("Authorization", s.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"filename\":\"me.png\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new ObjectMapper().readTree(body).get("data");
    }

    private static String pathAndQuery(String url) {
        URI uri = URI.create(url);
        return uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
    }

    @Test
    void 회원가입_중인_TEMP도_업로드_URL을_받아_PUT하고_imageUrl로_읽을_수_있다() throws Exception {
        Session temp = new AuthTestClient(mockMvc).newTemp();
        JsonNode urls = issue(temp);
        assertThat(urls.get("imageUrl").asText()).startsWith("http://localhost:8080/api/v1/files/profile/")
                .endsWith(".webp");

        byte[] image = {1, 2, 3, 4};
        mockMvc.perform(put(pathAndQuery(urls.get("uploadUrl").asText()))
                        .contentType("image/webp").content(image))
                .andExpect(status().isOk());
        mockMvc.perform(get(pathAndQuery(urls.get("imageUrl").asText())))
                .andExpect(status().isOk())
                .andExpect(content().bytes(image));
    }

    @Test
    void 빈_본문이나_폼_형식_업로드는_저장하지_않는다() throws Exception {
        JsonNode urls = issue(new AuthTestClient(mockMvc).newTemp());
        String upload = pathAndQuery(urls.get("uploadUrl").asText());
        mockMvc.perform(put(upload).contentType("image/webp").content(new byte[0]))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(upload).contentType("application/x-www-form-urlencoded").content("a=1&b=2"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(pathAndQuery(urls.get("imageUrl").asText()))).andExpect(status().isNotFound());
    }

    @Test
    void 서명이_틀리면_업로드를_거절한다() throws Exception {
        JsonNode urls = issue(new AuthTestClient(mockMvc).newTemp());
        String tampered = pathAndQuery(urls.get("uploadUrl").asText()).replaceAll("signature=[0-9a-f]{4}", "signature=0000");
        mockMvc.perform(put(tampered).contentType("image/webp").content(new byte[]{1}))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("INVALID_UPLOAD_URL"));
    }

    @Test
    void 다른_경로로_서명을_재사용할_수_없다() throws Exception {
        JsonNode urls = issue(new AuthTestClient(mockMvc).newTemp());
        String other = pathAndQuery(urls.get("uploadUrl").asText()).replace("/profile/", "/product/");
        mockMvc.perform(put(other).contentType("image/webp").content(new byte[]{1}))
                .andExpect(status().isForbidden());
    }

    @Test
    void 경로_조작_이름은_조회되지_않는다() throws Exception {
        mockMvc.perform(get("/api/v1/files/profile/..%2F..%2Fetc%2Fpasswd"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void 로그인하지_않으면_업로드_URL을_받을_수_없다() throws Exception {
        mockMvc.perform(post("/api/v1/user/profile-image-upload-url")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"filename\":\"me.png\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 서명_파라미터가_없으면_400() throws Exception {
        mockMvc.perform(put("/api/v1/files/profile/00000000-0000-0000-0000-000000000000.webp")
                        .contentType("image/webp").content(new byte[]{1}))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }
}
