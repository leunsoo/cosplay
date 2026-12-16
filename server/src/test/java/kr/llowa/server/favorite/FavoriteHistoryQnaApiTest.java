package kr.llowa.server.favorite;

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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import kr.llowa.server.support.AuthTestClient;
import kr.llowa.server.support.AuthTestClient.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;

/** 6단계: 찜(상품·행사·모임), 최근 본 상품, 최근 검색어, Q&A, 탈퇴 시 정리. */
@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
@Sql("/public-content.sql")
class FavoriteHistoryQnaApiTest {

    static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    AuthTestClient auth;

    @BeforeEach
    void setUp() {
        auth = new AuthTestClient(mockMvc);
    }

    Session member() throws Exception {
        return auth.newMember("찜" + UUID.randomUUID().toString().substring(0, 8));
    }

    ResultActions call(RequestBuilder req) throws Exception {
        return mockMvc.perform(req);
    }

    JsonNode ok(RequestBuilder req) throws Exception {
        return JSON.readTree(mockMvc.perform(req).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString()).get("data");
    }

    org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b, Session s, String body) {
        return b.header("Authorization", s.bearer()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    long createProduct(Session seller, String title) throws Exception {
        return ok(json(post("/api/v1/products"), seller, """
                {"title":"%s","price":1000,"description":"","priceNegotiable":false,
                 "shippingType":"included","standardShipping":0,"directTradeEnabled":"impossible",
                 "directTradeLocation":"","directTradePlace":"","mainImageUrl":"https://img/p.webp"}
                """.formatted(title))).get("id").asLong();
    }

    long createMeetup(Session host) throws Exception {
        return ok(json(post("/api/v1/meetups"), host, """
                {"title":"찜 모임","description":"d","scheduledAt":"2030-01-01T05:00:00Z","maxMembers":5,
                 "location":"서울숲","locationDetail":"","thumbnailUrl":""}
                """)).asLong();
    }

    int favoriteCount(long productId) {
        return jdbc.queryForObject("SELECT favorite_count FROM products WHERE id = ?", Integer.class, productId);
    }

    // ----- 찜 -----

    @Test
    void 상품_찜은_멱등이고_찜_수가_정확히_움직인다() throws Exception {
        Session seller = member();
        Session me = member();
        long productId = createProduct(seller, "찜 상품");
        String base = "/api/v1/users/" + me.uuid() + "/favorites";

        call(json(post(base), me, "{\"productId\":\"" + productId + "\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(true)).andExpect(jsonPath("$.data.totalCount").value(1));
        call(json(post(base), me, "{\"productId\":\"" + productId + "\"}"))
                .andExpect(jsonPath("$.data.totalCount").value(1)); // 두 번 눌러도 1개
        assertThat(favoriteCount(productId)).isEqualTo(1);
        call(get(base + "/" + productId + "/status").header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.isFavorited").value(true));
        call(get(base).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.products[0].productId").value(productId))
                .andExpect(jsonPath("$.data.products[0].status").value("SELLING"))
                .andExpect(jsonPath("$.data.products[0].favoritedAt").isString());
        call(get("/api/v1/products/" + productId)).andExpect(jsonPath("$.data.product.favoriteCount").value(1));

        call(delete(base + "/" + productId).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.totalCount").value(0));
        call(delete(base + "/" + productId).header("Authorization", me.bearer()))
                .andExpect(status().isOk()); // 이미 취소여도 성공, 수는 음수가 되지 않음
        assertThat(favoriteCount(productId)).isZero();
        call(get(base + "/" + productId + "/status").header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.isFavorited").value(false));
    }

    @Test
    void 같은_상품을_동시에_찜해도_한_번만_센다() throws Exception {
        Session seller = member();
        Session me = member();
        long productId = createProduct(seller, "동시 찜");
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> mockMvc.perform(json(post("/api/v1/users/" + me.uuid() + "/favorites"), me,
                        "{\"productId\":\"" + productId + "\"}")).andReturn().getResponse().getStatus());
            }
            for (Future<Integer> f : pool.invokeAll(calls)) {
                assertThat(f.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(favoriteCount(productId)).isEqualTo(1);
    }

    @Test
    void 남의_찜은_보거나_바꿀_수_없고_없는_대상은_404() throws Exception {
        Session me = member();
        Session other = member();
        call(get("/api/v1/users/" + other.uuid() + "/favorites").header("Authorization", me.bearer()))
                .andExpect(status().isForbidden());
        call(json(post("/api/v1/users/" + other.uuid() + "/favorite-events"), me, "{\"eventId\":1}"))
                .andExpect(status().isForbidden());
        call(get("/api/v1/users/" + me.uuid() + "/favorites")).andExpect(status().isUnauthorized());
        call(json(post("/api/v1/users/" + me.uuid() + "/favorites"), me, "{\"productId\":\"999999\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("PRODUCT_NOT_FOUND"));
        call(json(post("/api/v1/users/" + me.uuid() + "/favorites"), me, "{\"productId\":\"abc\"}"))
                .andExpect(status().isBadRequest());
        call(json(post("/api/v1/users/" + me.uuid() + "/favorite-events"), me, "{\"eventId\":999}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("EVENT_NOT_FOUND"));
    }

    @Test
    void 행사와_모임_찜_목록은_화면에_필요한_상태를_함께_준다() throws Exception {
        Session me = member();
        long meetupId = createMeetup(me);
        String user = "/api/v1/users/" + me.uuid();
        call(json(post(user + "/favorite-events"), me, "{\"eventId\":2}"))
                .andExpect(jsonPath("$.data.totalCount").value(1));
        call(json(post(user + "/favorite-meetups"), me, "{\"meetupId\":" + meetupId + "}"))
                .andExpect(jsonPath("$.data.totalCount").value(1));

        call(get(user + "/favorite-events").header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.events[0].eventId").value(2))
                .andExpect(jsonPath("$.data.events[0].status").isString())
                .andExpect(jsonPath("$.data.events[0].category").value("애니메이션"));
        call(get(user + "/favorite-meetups").header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.meetups[0].meetupId").value(meetupId))
                .andExpect(jsonPath("$.data.meetups[0].thumbnailUrl").value(""))
                .andExpect(jsonPath("$.data.meetups[0].currentMembers").value(1))
                .andExpect(jsonPath("$.data.meetups[0].status").value("ONGOING"));
        call(get(user + "/favorite-meetups/" + meetupId + "/status").header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.isFavorited").value(true));

        // 모임을 지우면 찜도 함께 사라진다(FK ON DELETE CASCADE)
        call(delete("/api/v1/meetups/" + meetupId).header("Authorization", me.bearer())).andExpect(status().isOk());
        call(get(user + "/favorite-meetups").header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.totalCount").value(0));
        call(delete(user + "/favorite-events/2").header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.totalCount").value(0));
    }

    // ----- 최근 본 상품 -----

    @Test
    void 최근_본_상품은_최신순이고_다시_보면_맨_앞으로_오며_20개까지만_남는다() throws Exception {
        Session seller = member();
        Session me = member();
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 22; i++) {
            ids.add(createProduct(seller, "상품" + i));
        }
        for (long id : ids) {
            call(json(post("/api/v1/recently-viewed"), me, "{\"uuid\":\"%s\",\"productId\":%d}".formatted(me.uuid(), id)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()))
                    .andExpect(content -> assertThat(content.getResponse().getContentAsString()).contains("\"data\":null"));
        }
        call(json(post("/api/v1/recently-viewed"), me,
                "{\"uuid\":\"%s\",\"productId\":%d}".formatted(me.uuid(), ids.get(5)))).andExpect(status().isOk());

        JsonNode list = ok(get("/api/v1/recently-viewed").param("uuid", me.uuid()).header("Authorization", me.bearer()));
        assertThat(list.get("totalCount").asInt()).isEqualTo(20);
        assertThat(list.get("products").get(0).get("id").asLong()).isEqualTo(ids.get(5));
        assertThat(list.get("products").get(1).get("id").asLong()).isEqualTo(ids.get(21));
        List<Long> shown = new ArrayList<>();
        list.get("products").forEach(p -> shown.add(p.get("id").asLong()));
        assertThat(shown).doesNotContain(ids.get(0), ids.get(1)).hasSize(20).doesNotHaveDuplicates();

        call(json(post("/api/v1/recently-viewed"), me, "{\"uuid\":\"someone-else\",\"productId\":1}"))
                .andExpect(status().isForbidden());
        call(delete("/api/v1/recently-viewed").param("uuid", me.uuid()).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.deletedCount").value(20));
    }

    // ----- 최근 검색어 -----

    @Test
    void 로그인하고_검색하면_검색어가_남고_비로그인은_남지_않는다() throws Exception {
        Session me = member();
        for (int i = 0; i < 12; i++) {
            call(get("/api/v1/products/search").param("keyword", "키워드" + i).header("Authorization", me.bearer()))
                    .andExpect(status().isOk());
        }
        call(get("/api/v1/products/search").param("keyword", "  키워드3  ").header("Authorization", me.bearer()));
        call(get("/api/v1/products/search").param("keyword", "두번째페이지").param("page", "2")
                .header("Authorization", me.bearer()));
        call(get("/api/v1/products/search").param("keyword", "익명")).andExpect(status().isOk());

        JsonNode keywords = ok(get("/api/v1/search-keywords").param("uuid", me.uuid())
                .header("Authorization", me.bearer())).get("keywords");
        List<String> words = new ArrayList<>();
        keywords.forEach(k -> words.add(k.get("keyword").asText()));
        assertThat(words).hasSize(10).first().isEqualTo("키워드3");
        assertThat(words).doesNotContain("키워드0", "키워드1", "두번째페이지", "익명").doesNotHaveDuplicates();

        long firstId = keywords.get(0).get("id").asLong();
        Session other = member();
        call(delete("/api/v1/search-keywords/" + firstId).param("uuid", other.uuid())
                .header("Authorization", other.bearer())).andExpect(status().isNotFound());
        call(delete("/api/v1/search-keywords/" + firstId).param("uuid", me.uuid()).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.deletedKeywordId").value(firstId))
                .andExpect(jsonPath("$.data.message").isString());
        call(delete("/api/v1/search-keywords").param("uuid", me.uuid()).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.message").isString());
        call(get("/api/v1/search-keywords").param("uuid", me.uuid()).header("Authorization", me.bearer()))
                .andExpect(jsonPath("$.data.keywords", hasSize(0)));
    }

    // ----- Q&A -----

    @Test
    void 문의는_누구나_보고_작성자만_고치고_지운다() throws Exception {
        Session writer = member();
        Session other = member();
        String id = ok(json(post("/api/v1/qna-posts"), writer, "{\"title\":\"배송 문의\",\"content\":\"언제 오나요\"}"))
                .asText();
        assertThat(id).matches("\\d+");

        call(get("/api/v1/qna-posts")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(Long.parseLong(id)))
                .andExpect(jsonPath("$.data[0].inquirer").value(org.hamcrest.Matchers.startsWith("찜")))
                .andExpect(jsonPath("$.data[0].isAnswer").value(false));
        call(get("/api/v1/qna-posts/" + id)).andExpect(jsonPath("$.data.content").value("언제 오나요"))
                .andExpect(jsonPath("$.data.answer").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(content -> assertThat(content.getResponse().getContentAsString())
                        .contains("\"answer\":null", "\"answerAt\":null"));

        call(json(put("/api/v1/qna-posts"), other, "{\"id\":%s,\"title\":\"x\",\"content\":\"y\"}".formatted(id)))
                .andExpect(status().isForbidden());
        call(delete("/api/v1/qna-posts/" + id).header("Authorization", other.bearer())).andExpect(status().isForbidden());
        call(json(put("/api/v1/qna-posts"), writer, "{\"id\":%s,\"title\":\"배송 문의(수정)\",\"content\":\"급해요\"}"
                .formatted(id))).andExpect(jsonPath("$.data").value(id));
        call(get("/api/v1/qna-posts/" + id)).andExpect(jsonPath("$.data.title").value("배송 문의(수정)"));
        call(json(post("/api/v1/qna-posts"), writer, "{\"title\":\"\",\"content\":\"y\"}"))
                .andExpect(status().isBadRequest());
        call(post("/api/v1/qna-posts").contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\",\"content\":\"b\"}"))
                .andExpect(status().isUnauthorized());

        call(delete("/api/v1/qna-posts/" + id).header("Authorization", writer.bearer()))
                .andExpect(jsonPath("$.data").value(id));
        call(get("/api/v1/qna-posts/" + id)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("QNA_NOT_FOUND"));
    }

    @Test
    void 답변이_달린_문의는_isAnswer와_답변_시각을_준다() throws Exception {
        Session writer = member();
        String id = ok(json(post("/api/v1/qna-posts"), writer, "{\"title\":\"t\",\"content\":\"c\"}")).asText();
        jdbc.update("UPDATE qna_posts SET answer = '답변입니다', answered_at = '2026-12-16 10:00:00' WHERE id = ?",
                Long.parseLong(id));
        call(get("/api/v1/qna-posts")).andExpect(jsonPath("$.data[0].isAnswer").value(true));
        call(get("/api/v1/qna-posts/" + id)).andExpect(jsonPath("$.data.answer").value("답변입니다"))
                .andExpect(jsonPath("$.data.answerAt").value("2026-12-16T10:00:00"));
    }

    // ----- 탈퇴·공통 -----

    @Test
    void 탈퇴하면_찜과_기록이_지워지고_상품_찜_수가_돌아온다() throws Exception {
        Session seller = member();
        Session me = member();
        long productId = createProduct(seller, "탈퇴 상품");
        call(json(post("/api/v1/users/" + me.uuid() + "/favorites"), me, "{\"productId\":\"" + productId + "\"}"));
        call(json(post("/api/v1/users/" + me.uuid() + "/favorite-events"), me, "{\"eventId\":1}"));
        call(json(post("/api/v1/recently-viewed"), me, "{\"uuid\":\"%s\",\"productId\":%d}".formatted(me.uuid(), productId)));
        call(get("/api/v1/products/search").param("keyword", "탈퇴").header("Authorization", me.bearer()));
        String qnaId = ok(json(post("/api/v1/qna-posts"), me, "{\"title\":\"t\",\"content\":\"c\"}")).asText();
        assertThat(favoriteCount(productId)).isEqualTo(1);

        call(json(post("/api/v1/auth/unregister"), me, "{\"uuid\":\"" + me.uuid() + "\"}")).andExpect(status().isOk());

        assertThat(favoriteCount(productId)).isZero();
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE uuid = ?", Long.class, me.uuid());
        for (String table : List.of("favorite_products", "favorite_events", "recently_viewed_products",
                "search_keywords")) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?", Long.class, userId))
                    .as(table).isZero();
        }
        // 문의글은 남고 작성자는 탈퇴한 회원으로 보인다
        call(get("/api/v1/qna-posts/" + qnaId)).andExpect(jsonPath("$.data.inquirer").value("탈퇴한 회원"));
    }

    @Test
    void 지원하지_않는_HTTP_메서드는_405() throws Exception {
        Session me = member();
        call(post("/api/v1/notices").header("Authorization", me.bearer())).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }
}
