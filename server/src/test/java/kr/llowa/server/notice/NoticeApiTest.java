package kr.llowa.server.notice;

import kr.llowa.server.support.MySqlTest;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
@Sql("/public-content.sql")
class NoticeApiTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void 중요_공지가_먼저_나온다() throws Exception {
        mockMvc.perform(get("/api/v1/notices"))
                .andExpect(jsonPath("$.data[*].title").value(contains("중요 공지", "일반 공지")))
                .andExpect(jsonPath("$.data[0].isImportant").value(true));
    }

    @Test
    void 상세_조회시_조회수가_1_증가한다() throws Exception {
        mockMvc.perform(get("/api/v1/notices/2")).andExpect(jsonPath("$.data.viewCount").value(4));
        mockMvc.perform(get("/api/v1/notices/2")).andExpect(jsonPath("$.data.viewCount").value(5));
    }

    @Test
    void 없는_공지는_404() throws Exception {
        mockMvc.perform(get("/api/v1/notices/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOTICE_NOT_FOUND"));
    }
}
