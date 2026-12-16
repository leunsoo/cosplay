package kr.llowa.server.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;
import kr.llowa.server.qna.QnaPost;
import kr.llowa.server.qna.QnaPostRepository;
import kr.llowa.server.support.FixedClockConfig;
import kr.llowa.server.support.MySqlTest;
import kr.llowa.server.user.OAuthProvider;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** A2(감사 시각이 Clock을 따름), A3(목록 상한). */
@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class ServerHardeningTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    UserRepository userRepository;
    @Autowired
    QnaPostRepository qnaRepository;

    @AfterEach
    void cleanUp() {
        qnaRepository.deleteAll();
    }

    @Autowired
    org.springframework.core.env.Environment env;

    @Test
    void main_설정이_테스트에도_적용된다() {
        assertThat(env.getProperty("spring.jpa.properties.hibernate.default_batch_fetch_size")).isEqualTo("100");
        assertThat(env.getProperty("spring.datasource.url")).startsWith("jdbc:mysql:");
        assertThat(env.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health");
    }

    @Test
    void createdAt은_JVM_시간대가_아니라_고정_Clock을_따른다() {
        // 고정 시각 2026-12-16T03:00:00Z = 서울 12:00
        User user = userRepository.save(User.newTemp(OAuthProvider.GOOGLE, "audit-" + UUID.randomUUID(), null));

        assertThat(user.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 16, 12, 0));
        assertThat(user.getUpdatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 16, 12, 0));
    }

    @Test
    void 문의_목록은_101건_이상이어도_최신순_100건만_준다() throws Exception {
        User author = userRepository.save(User.newTemp(OAuthProvider.GOOGLE, "limit-" + UUID.randomUUID(), null));
        for (int i = 1; i <= ListLimits.MAX_LIST_SIZE + 1; i++) {
            qnaRepository.save(new QnaPost(author, "문의 " + i, "내용"));
        }

        mockMvc.perform(get("/api/v1/qna-posts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(ListLimits.MAX_LIST_SIZE))
                .andExpect(jsonPath("$.data[0].title").value("문의 101"))
                .andExpect(jsonPath("$.data[99].title").value("문의 2"));
    }

    @Test
    void 헬스체크는_인증_없이_UP이고_다른_actuator_경로는_열려_있지_않다() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());

        int info = mockMvc.perform(get("/actuator/info")).andReturn().getResponse().getStatus();
        int env = mockMvc.perform(get("/actuator/env")).andReturn().getResponse().getStatus();
        assertThat(info).isIn(401, 403, 404);
        assertThat(env).isIn(401, 403, 404);
    }
}
