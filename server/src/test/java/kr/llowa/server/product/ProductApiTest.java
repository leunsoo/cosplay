package kr.llowa.server.product;

import kr.llowa.server.support.MySqlTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import kr.llowa.server.support.AuthTestClient;
import kr.llowa.server.support.AuthTestClient.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@MySqlTest
@SpringBootTest
@AutoConfigureMockMvc
class ProductApiTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    AuthTestClient client;

    @BeforeEach
    void setUp() {
        // 목록·검색 테스트가 다른 테스트의 상품에 영향받지 않도록 비운다
        jdbc.update("delete from chat_rooms");
        jdbc.update("delete from favorite_products");
        jdbc.update("delete from recently_viewed_products");
        jdbc.update("delete from products");
        client = new AuthTestClient(mockMvc);
    }

    static String body(String title, int price, String shippingType, String directTrade, boolean negotiable) {
        return """
                {"title":"%s","price":%d,"description":"<p>설명</p>","priceNegotiable":%s,
                 "shippingType":"%s","standardShipping":3000,"directTradeEnabled":"%s",
                 "directTradeLocation":"서울 동대문구","directTradePlace":"용두역","mainImageUrl":"https://img/main.webp"}
                """.formatted(title, price, negotiable, shippingType, directTrade);
    }

    long create(Session s, String json) throws Exception {
        String res = mockMvc.perform(post("/api/v1/products").param("uuid", s.uuid())
                        .header("Authorization", s.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new ObjectMapper().readTree(res).at("/data/id").asLong();
    }

    Session member() throws Exception {
        return client.newMember("판매" + UUID.randomUUID().toString().substring(0, 8));
    }

    @Test
    void 회원은_상품을_등록하고_상세에서_판매자와_함께_보인다() throws Exception {
        Session seller = member();
        long id = create(seller, body("에렌 코스프레", 35000, "separate", "possible", true));

        mockMvc.perform(get("/api/v1/products/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.product.title").value("에렌 코스프레"))
                .andExpect(jsonPath("$.data.product.status").value("SELLING"))
                .andExpect(jsonPath("$.data.product.shippingType").value("SEPARATE"))
                .andExpect(jsonPath("$.data.product.standardShipping").value(3000))
                .andExpect(jsonPath("$.data.product.directTradeEnabled").value(true))
                .andExpect(jsonPath("$.data.product.deliveryMethod").value("택배 또는 직거래"))
                .andExpect(jsonPath("$.data.product.viewCount").value(1))
                .andExpect(jsonPath("$.data.product.createdAt").value(org.hamcrest.Matchers.matchesPattern(
                        "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}")))
                .andExpect(jsonPath("$.data.seller.uuid").value(seller.uuid()))
                .andExpect(jsonPath("$.data.sellerOtherProducts", hasSize(0)));
    }

    @Test
    void 배송비_포함이면_배송비를_저장하지_않고_직거래_불가면_장소도_지운다() throws Exception {
        long id = create(member(), body("포함상품", 1000, "included", "impossible", false));
        mockMvc.perform(get("/api/v1/products/" + id))
                .andExpect(jsonPath("$.data.product.shippingType").value("INCLUDED"))
                .andExpect(jsonPath("$.data.product.standardShipping").value(nullValue()))
                .andExpect(jsonPath("$.data.product.directTradePlace").value(nullValue()))
                .andExpect(jsonPath("$.data.product.deliveryMethod").value("택배"));
    }

    @Test
    void 설명_HTML의_스크립트와_이벤트_핸들러는_제거된다() throws Exception {
        String json = body("XSS", 1, "included", "possible", false).replace("<p>설명</p>",
                "<p onclick=\\\"alert(1)\\\">안녕</p><script>alert(1)</script><img src=\\\"https://img/a.webp\\\" onerror=\\\"alert(1)\\\"><a href=\\\"javascript:alert(1)\\\">x</a>");
        long id = create(member(), json);
        mockMvc.perform(get("/api/v1/products/" + id))
                .andExpect(jsonPath("$.data.product.description", not(containsString("script"))))
                .andExpect(jsonPath("$.data.product.description", not(containsString("onclick"))))
                .andExpect(jsonPath("$.data.product.description", not(containsString("onerror"))))
                .andExpect(jsonPath("$.data.product.description", not(containsString("javascript:"))))
                .andExpect(jsonPath("$.data.product.description", containsString("<img src=\"https://img/a.webp\">")))
                .andExpect(jsonPath("$.data.product.description", containsString("안녕")));
    }

    @Test
    void 상세를_볼_때마다_조회수가_오른다() throws Exception {
        long id = create(member(), body("조회수", 1, "included", "possible", false));
        mockMvc.perform(get("/api/v1/products/" + id)).andExpect(jsonPath("$.data.product.viewCount").value(1));
        mockMvc.perform(get("/api/v1/products/" + id)).andExpect(jsonPath("$.data.product.viewCount").value(2));
    }

    @Test
    void 목록은_최신순_12개씩이고_배지가_붙는다() throws Exception {
        Session s = member();
        for (int i = 1; i <= 13; i++) {
            create(s, body("상품" + i, i, i == 13 ? "included" : "separate", "impossible", i == 13));
        }
        mockMvc.perform(get("/api/v1/products").param("page", "1"))
                .andExpect(jsonPath("$.data.products", hasSize(12)))
                .andExpect(jsonPath("$.data.products[0].title").value("상품13"))
                .andExpect(jsonPath("$.data.products[0].badges[*].label").value(contains("거래제안가능", "배송비포함")))
                .andExpect(jsonPath("$.data.pagination.currentPage").value(1))
                .andExpect(jsonPath("$.data.pagination.totalElements").value(13))
                .andExpect(jsonPath("$.data.pagination.totalPages").value(2))
                .andExpect(jsonPath("$.data.pagination.hasNext").value(true));
        mockMvc.perform(get("/api/v1/products").param("page", "2"))
                .andExpect(jsonPath("$.data.products[*].title").value(contains("상품1")))
                .andExpect(jsonPath("$.data.pagination.hasPrevious").value(true));
    }

    @Test
    void 페이지는_1부터() throws Exception {
        mockMvc.perform(get("/api/v1/products").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void 검색은_제목_부분일치이고_와일드카드는_문자로_취급한다() throws Exception {
        Session s = member();
        create(s, body("나루토 세트", 1, "included", "possible", false));
        create(s, body("100% 새상품", 1, "included", "possible", false));
        create(s, body("루피 의상", 1, "included", "possible", false));

        mockMvc.perform(get("/api/v1/products/search").param("keyword", "나루토").param("page", "1"))
                .andExpect(jsonPath("$.data.products[*].title").value(contains("나루토 세트")))
                .andExpect(jsonPath("$.data.pagination.pageSize").value(10));
        mockMvc.perform(get("/api/v1/products/search").param("keyword", "%").param("page", "1"))
                .andExpect(jsonPath("$.data.products[*].title").value(contains("100% 새상품")));
        mockMvc.perform(get("/api/v1/products/search").param("keyword", "_").param("page", "1"))
                .andExpect(jsonPath("$.data.products", hasSize(0)));
    }

    @Test
    void 남의_상품은_수정_상태변경_삭제할_수_없다() throws Exception {
        Session owner = member();
        Session other = member();
        long id = create(owner, body("내상품", 1, "included", "possible", false));
        String json = body("뺏기", 1, "included", "possible", false);

        mockMvc.perform(put("/api/v1/products/" + id).param("uuid", owner.uuid()) // uuid 파라미터를 속여도 소용없다
                        .header("Authorization", other.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/products/" + id + "/status").header("Authorization", other.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SOLD\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/products/" + id).header("Authorization", other.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void 판매자는_수정_상태변경_삭제할_수_있고_삭제하면_404() throws Exception {
        Session owner = member();
        long id = create(owner, body("수정전", 1, "included", "possible", false));

        mockMvc.perform(put("/api/v1/products/" + id).header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body("수정후", 2, "included", "possible", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("수정후"))
                .andExpect(jsonPath("$.data.updatedAt").isString());
        mockMvc.perform(patch("/api/v1/products/" + id + "/status").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESERVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESERVED"));
        mockMvc.perform(patch("/api/v1/products/" + id + "/status").header("Authorization", owner.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELETED\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/v1/products/" + id).header("Authorization", owner.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELETED"));

        mockMvc.perform(get("/api/v1/products/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PRODUCT_NOT_FOUND"));
        mockMvc.perform(get("/api/v1/products")).andExpect(jsonPath("$.data.products", hasSize(0)));
    }

    @Test
    void 비회원과_TEMP는_등록할_수_없다() throws Exception {
        String json = body("비회원", 1, "included", "possible", false);
        mockMvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isUnauthorized());
        Session temp = client.newTemp();
        mockMvc.perform(post("/api/v1/products").header("Authorization", temp.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isForbidden());
    }

    @Test
    void 제목이_20자를_넘으면_400() throws Exception {
        Session s = member();
        mockMvc.perform(post("/api/v1/products").header("Authorization", s.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("가".repeat(21), 1, "included", "possible", false)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 상세의_판매자_다른_상품은_최대_3개이고_자기_자신과_삭제된_상품은_빠진다() throws Exception {
        Session s = member();
        long deleted = create(s, body("삭제됨", 1, "included", "possible", false));
        create(s, body("다른1", 1, "included", "possible", false));
        create(s, body("다른2", 1, "included", "possible", false));
        create(s, body("다른3", 1, "included", "possible", false));
        create(s, body("다른4", 1, "included", "possible", false));
        long me = create(s, body("본문상품", 1, "included", "possible", false));
        mockMvc.perform(delete("/api/v1/products/" + deleted).header("Authorization", s.bearer()));

        mockMvc.perform(get("/api/v1/products/" + me))
                .andExpect(jsonPath("$.data.sellerOtherProducts[*].title").value(contains("다른4", "다른3", "다른2")));
    }

    @Test
    void 판매자_상점_프로필과_상품_목록() throws Exception {
        Session s = member();
        create(s, body("상점1", 1, "included", "possible", false));
        create(s, body("상점2", 1, "included", "possible", false));
        mockMvc.perform(get("/api/v1/sellers/" + s.uuid()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uuid").value(s.uuid()))
                .andExpect(jsonPath("$.data.name").isString())
                .andExpect(jsonPath("$.data.introduction").value("코스프레 좋아해요"));
        mockMvc.perform(get("/api/v1/sellers/" + s.uuid() + "/products").param("page", "1").param("size", "1"))
                .andExpect(jsonPath("$.data.products[*].title").value(contains("상점2")))
                .andExpect(jsonPath("$.data.pagination.totalElements").value(2));
        mockMvc.perform(get("/api/v1/sellers/nobody"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 이미지_업로드_URL은_요청한_개수만큼_최대_10개() throws Exception {
        Session s = member();
        mockMvc.perform(post("/api/v1/products/upload-urls").header("Authorization", s.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"imageType\":\"detail\",\"imageCount\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uploadUrls", hasSize(3)))
                .andExpect(jsonPath("$.data.uploadUrls[0].imageUrl", containsString("/api/v1/files/product/")));
        mockMvc.perform(post("/api/v1/products/upload-urls").header("Authorization", s.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"imageType\":\"detail\",\"imageCount\":11}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void LIKE_이스케이프() {
        assertThat(ProductService.escapeLike("100%_!")).isEqualTo("100!%!_!!");
    }

    @Test
    void 대표_이미지는_http_URL만_허용() throws Exception {
        Session s = member();
        mockMvc.perform(post("/api/v1/products").header("Authorization", s.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("이미지", 1, "included", "possible", false)
                                .replace("https://img/main.webp", "javascript:alert(1)")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 가입_전_TEMP_계정은_상점이_없다() throws Exception {
        Session temp = client.newTemp();
        mockMvc.perform(get("/api/v1/sellers/" + temp.uuid())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/sellers/" + temp.uuid() + "/products")).andExpect(status().isNotFound());
    }
}
