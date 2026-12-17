package kr.llowa.server.event;

import kr.llowa.server.support.MySqlTest;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import kr.llowa.server.support.FixedClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
@Sql("/public-content.sql")
class EventApiTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void 전체_목록은_시작일순이고_상태는_오늘_기준으로_계산된다() throws Exception {
        mockMvc.perform(get("/api/v1/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data[*].title").value(contains("종료 행사", "진행 행사", "예정 행사")))
                .andExpect(jsonPath("$.data[*].status").value(contains("CLOSED", "ONGOING", "UPCOMING")));
    }

    @Test
    void 상태로_필터링한다() throws Exception {
        mockMvc.perform(get("/api/v1/events").param("status", "ONGOING"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].title").value("진행 행사"));
    }

    @Test
    void 잘못된_상태값은_400과_에러코드() throws Exception {
        mockMvc.perform(get("/api/v1/events").param("status", "WRONG"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void 상세는_일정을_시간순으로_포함한다() throws Exception {
        mockMvc.perform(get("/api/v1/events/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.eventId").value(1))
                .andExpect(jsonPath("$.data.status").value("UPCOMING"))
                .andExpect(jsonPath("$.data.uploader").doesNotExist())
                .andExpect(jsonPath("$.data.schedules[*].content").value(contains("입장", "퍼레이드")))
                .andExpect(jsonPath("$.data.schedules[0].time").value("10:00"));
    }

    @Test
    void 없는_행사는_404() throws Exception {
        mockMvc.perform(get("/api/v1/events/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
    }
}
