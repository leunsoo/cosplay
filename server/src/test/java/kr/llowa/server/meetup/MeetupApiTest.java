package kr.llowa.server.meetup;

import kr.llowa.server.support.MySqlTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import kr.llowa.server.support.AuthTestClient;
import kr.llowa.server.support.AuthTestClient.Session;
import kr.llowa.server.support.FixedClockConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** 오늘 = 2026-12-16(서울) 고정. */
@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class MeetupApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    AuthTestClient client;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from meetups");
        client = new AuthTestClient(mockMvc);
    }

    Session member() throws Exception {
        return client.newMember("모임" + UUID.randomUUID().toString().substring(0, 8));
    }

    static String body(String title, String scheduledAt, int maxMembers) {
        return """
                {"title":"%s","description":"같이 촬영해요","scheduledAt":"%s","maxMembers":%d,
                 "location":"서울숲","locationDetail":"정문","thumbnailUrl":"https://img/m.webp"}
                """.formatted(title, scheduledAt, maxMembers);
    }

    long create(Session s, String json) throws Exception {
        String res = mockMvc.perform(post("/api/v1/meetups").header("Authorization", s.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new ObjectMapper().readTree(res).get("data").asLong();
    }

    void join(Session s, long id, int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/v1/meetups/" + id + "/join").header("Authorization", s.bearer()))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void 모임을_만들면_주최자가_첫_참가자이고_UTC_일시는_서울_시각으로_저장된다() throws Exception {
        Session host = member();
        long id = create(host, body("촬영회", "2026-12-20T05:00:00.000Z", 5));

        mockMvc.perform(get("/api/v1/meetups/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.meetupId").value(id))
                .andExpect(jsonPath("$.data.host.uuid").value(host.uuid()))
                .andExpect(jsonPath("$.data.scheduledAt").value("2026-12-20T14:00:00"))
                .andExpect(jsonPath("$.data.currentMembers").value(1))
                .andExpect(jsonPath("$.data.status").value("ONGOING"));
        mockMvc.perform(get("/api/v1/meetups/" + id + "/members"))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].user.uuid").value(host.uuid()));
    }

    @Test
    void 지난_일시로는_만들_수_없다() throws Exception {
        Session host = member();
        mockMvc.perform(post("/api/v1/meetups").header("Authorization", host.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body("과거", "2026-12-01T05:00:00.000Z", 5)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 목록은_진행중_가까운순_다음_종료_최근순이고_상태로_거를_수_있다() throws Exception {
        Session host = member();
        long later = create(host, body("나중", "2026-12-30T03:00:00Z", 5));
        long sooner = create(host, body("곧", "2026-12-18T03:00:00Z", 5));
        long today = create(host, body("오늘저녁", "2026-12-16T10:00:00Z", 5));
        long old1 = create(host, body("지난1", "2026-12-17T03:00:00Z", 5));
        long old2 = create(host, body("지난2", "2026-12-17T03:00:00Z", 5));
        jdbc.update("update meetups set scheduled_at = '2026-12-10 12:00:00' where id = ?", old1);
        jdbc.update("update meetups set scheduled_at = '2026-12-15 23:59:00' where id = ?", old2);

        mockMvc.perform(get("/api/v1/meetups").param("status", "ALL"))
                .andExpect(jsonPath("$.data[*].meetupId").value(contains((int) today, (int) sooner, (int) later,
                        (int) old2, (int) old1)))
                .andExpect(jsonPath("$.data[3].status").value("CLOSED"));
        mockMvc.perform(get("/api/v1/meetups").param("status", "CLOSED"))
                .andExpect(jsonPath("$.data", hasSize(2)));
        mockMvc.perform(get("/api/v1/meetups").param("status", "ONGOING"))
                .andExpect(jsonPath("$.data", hasSize(3)));
        mockMvc.perform(get("/api/v1/meetups").param("status", "WRONG"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 참가와_탈퇴() throws Exception {
        Session host = member();
        Session guest = member();
        long id = create(host, body("참가", "2026-12-20T05:00:00Z", 5));

        join(guest, id, 200);
        mockMvc.perform(get("/api/v1/meetups/" + id)).andExpect(jsonPath("$.data.currentMembers").value(2));
        join(guest, id, 409); // 중복
        mockMvc.perform(delete("/api/v1/meetups/" + id + "/join").header("Authorization", guest.bearer()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/meetups/" + id)).andExpect(jsonPath("$.data.currentMembers").value(1));
        mockMvc.perform(delete("/api/v1/meetups/" + id + "/join").header("Authorization", guest.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NOT_JOINED"));
        mockMvc.perform(delete("/api/v1/meetups/" + id + "/join").header("Authorization", host.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("HOST_CANNOT_LEAVE"));
    }

    @Test
    void 정원이_차거나_종료된_모임에는_참가할_수_없다() throws Exception {
        Session host = member();
        long full = create(host, body("정원2", "2026-12-20T05:00:00Z", 2));
        join(member(), full, 200);
        mockMvc.perform(post("/api/v1/meetups/" + full + "/join").header("Authorization", member().bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MEETUP_FULL"));

        long closed = create(host, body("종료", "2026-12-20T05:00:00Z", 5));
        jdbc.update("update meetups set scheduled_at = '2026-12-15 12:00:00' where id = ?", closed);
        mockMvc.perform(post("/api/v1/meetups/" + closed + "/join").header("Authorization", member().bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MEETUP_CLOSED"));
    }

    @Test
    void 동시에_참가해도_정원을_넘지_않는다() throws Exception {
        Session host = member();
        long id = create(host, body("동시", "2026-12-20T05:00:00Z", 3)); // 남은 자리 2
        List<Session> guests = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            guests.add(member());
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (Session g : guests) {
            results.add(pool.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/v1/meetups/" + id + "/join").header("Authorization", g.bearer()))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        int ok = 0;
        for (Future<Integer> f : results) {
            if (f.get() == 200) ok++;
        }
        pool.shutdown();

        assertThat(ok).isEqualTo(2);
        Integer count = jdbc.queryForObject("select count(*) from meetup_members where meetup_id = ?", Integer.class, id);
        Integer current = jdbc.queryForObject("select current_members from meetups where id = ?", Integer.class, id);
        assertThat(count).isEqualTo(3);
        assertThat(current).isEqualTo(3);
    }

    @Test
    void 주최자만_수정할_수_있다() throws Exception {
        Session host = member();
        Session other = member();
        long id = create(host, body("수정", "2026-12-20T05:00:00Z", 5));
        join(other, id, 200);

        mockMvc.perform(put("/api/v1/meetups/" + id).header("Authorization", other.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body("뺏기", "2026-12-20T05:00:00Z", 5)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/meetups/" + id).header("Authorization", host.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body("수정됨", "2026-12-21T05:00:00Z", 10)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/meetups/" + id))
                .andExpect(jsonPath("$.data.title").value("수정됨"))
                .andExpect(jsonPath("$.data.maxMembers").value(10));
    }

    @Test
    void 정원을_현재_인원보다_적게_바꾸면_409() throws Exception {
        Session host = member();
        long id = create(host, body("정원축소", "2026-12-20T05:00:00Z", 5));
        join(member(), id, 200);
        join(member(), id, 200);
        mockMvc.perform(put("/api/v1/meetups/" + id).header("Authorization", host.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body("정원축소", "2026-12-20T05:00:00Z", 2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MAX_MEMBERS_TOO_SMALL"));
    }

    @Test
    void 주최자가_삭제하면_참가자도_함께_지워진다() throws Exception {
        Session host = member();
        long id = create(host, body("삭제", "2026-12-20T05:00:00Z", 5));
        join(member(), id, 200);
        mockMvc.perform(delete("/api/v1/meetups/" + id).header("Authorization", member().bearer()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/meetups/" + id).header("Authorization", host.bearer()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/meetups/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MEETUP_NOT_FOUND"));
        assertThat(jdbc.queryForObject("select count(*) from meetup_members where meetup_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void 비회원은_참가할_수_없고_썸네일_업로드_URL은_회원만() throws Exception {
        Session host = member();
        long id = create(host, body("비회원", "2026-12-20T05:00:00Z", 5));
        mockMvc.perform(post("/api/v1/meetups/" + id + "/join")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/meetups/presigned-url").contentType(MediaType.APPLICATION_JSON)
                .content("{\"filename\":\"a.png\"}")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/meetups/presigned-url").header("Authorization", host.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"filename\":\"a.png\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imageUrl").value(org.hamcrest.Matchers.containsString("/files/meetup/")));
    }

    @Test
    void 종료된_모임은_수정_탈퇴할_수_없고_수정으로_과거로_옮길_수도_없다() throws Exception {
        Session host = member();
        Session guest = member();
        long id = create(host, body("종료전", "2026-12-20T05:00:00Z", 5));
        join(guest, id, 200);
        mockMvc.perform(put("/api/v1/meetups/" + id).header("Authorization", host.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body("과거로", "2026-12-01T05:00:00Z", 5)))
                .andExpect(status().isBadRequest());

        jdbc.update("update meetups set scheduled_at = '2026-12-15 12:00:00' where id = ?", id);
        mockMvc.perform(put("/api/v1/meetups/" + id).header("Authorization", host.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body("되살리기", "2026-12-25T05:00:00Z", 5)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MEETUP_CLOSED"));
        mockMvc.perform(delete("/api/v1/meetups/" + id + "/join").header("Authorization", guest.bearer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("MEETUP_CLOSED"));
    }
}
