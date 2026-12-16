package kr.llowa.server.chat;

import kr.llowa.server.support.MySqlTest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import kr.llowa.server.support.AuthTestClient;
import kr.llowa.server.support.AuthTestClient.Session;
import kr.llowa.server.support.StompTestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

/** 실제 포트로 서버를 띄우고 SockJS + STOMP로 접속해 채팅을 주고받는다. REST는 MockMvc. */
@MySqlTest
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Sql("/public-content.sql")
class ChatFlowTest {

    static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    int port;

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
        return auth.newMember("채팅" + UUID.randomUUID().toString().substring(0, 8));
    }

    JsonNode json(String body) throws Exception {
        return JSON.readTree(body);
    }

    JsonNode perform(org.springframework.test.web.servlet.RequestBuilder req) throws Exception {
        return json(mockMvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data");
    }

    long createProduct(Session seller) throws Exception {
        return perform(post("/api/v1/products").header("Authorization", seller.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"채팅 상품","price":1000,"description":"","priceNegotiable":false,
                         "shippingType":"included","standardShipping":0,"directTradeEnabled":"impossible",
                         "directTradeLocation":"","directTradePlace":"","mainImageUrl":"https://img/p.webp"}
                        """)).get("id").asLong();
    }

    long createRoom(Session buyer, Session seller, long productId) throws Exception {
        return perform(post("/api/v1/chat/rooms").header("Authorization", buyer.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":%d,\"buyerUuid\":\"%s\",\"sellerUuid\":\"%s\"}"
                        .formatted(productId, buyer.uuid(), seller.uuid()))).get("id").asLong();
    }

    long createMeetup(Session host) throws Exception {
        return perform(post("/api/v1/meetups").header("Authorization", host.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"채팅 모임","description":"d","scheduledAt":"2030-01-01T05:00:00Z","maxMembers":5,
                         "location":"서울숲","locationDetail":"","thumbnailUrl":""}
                        """)).asLong();
    }

    static JsonNode take(BlockingQueue<String> q) throws Exception {
        String body = q.poll(5, TimeUnit.SECONDS);
        assertThat(body).as("5초 안에 메시지를 받아야 함").isNotNull();
        return JSON.readTree(body);
    }

    @Test
    void 거래_채팅_전체_흐름() throws Exception {
        Session seller = member();
        Session buyer = member();
        long productId = createProduct(seller);
        long roomId = createRoom(buyer, seller, productId);
        assertThat(createRoom(buyer, seller, productId)).as("같은 상품·구매자면 같은 방").isEqualTo(roomId);

        try (StompTestClient b = StompTestClient.connect(port, buyer.accessToken());
                StompTestClient s = StompTestClient.connect(port, seller.accessToken())) {
            BlockingQueue<String> sellerRoom = s.subscribe("/topic/chat.rooms." + roomId);
            BlockingQueue<String> sellerList = s.subscribe("/topic/chat.lists." + seller.uuid());
            BlockingQueue<String> buyerRoom = b.subscribe("/topic/chat.rooms." + roomId);

            // senderUuid를 판매자로 속여 보내도 서버는 인증된 구매자로 저장한다
            b.send("/app/chat.rooms." + roomId + ".send",
                    "{\"senderUuid\":\"%s\",\"message\":\"안녕하세요\",\"type\":\"TEXT\"}".formatted(seller.uuid()));

            JsonNode received = take(sellerRoom);
            assertThat(received.get("type").asText()).isEqualTo("MESSAGE");
            assertThat(received.get("read").isNull()).isTrue();
            assertThat(received.at("/message/senderUuid").asText()).isEqualTo(buyer.uuid());
            assertThat(received.at("/message/message").asText()).isEqualTo("안녕하세요");
            assertThat(received.at("/message/isRead").asBoolean()).isFalse();
            assertThat(take(buyerRoom).at("/message/id").asLong()).isEqualTo(received.at("/message/id").asLong());
            assertThat(take(sellerList).get("roomId").asLong()).isEqualTo(roomId);
        }

        // 판매자 채팅 목록: 마지막 메시지와 안 읽은 수
        mockMvc.perform(get("/api/v1/chat/rooms").param("userUuid", seller.uuid())
                        .header("Authorization", seller.bearer()))
                .andExpect(jsonPath("$.data[0].roomId").value(roomId))
                .andExpect(jsonPath("$.data[0].opponentNickname").isString())
                .andExpect(jsonPath("$.data[0].productTitle").value("채팅 상품"))
                .andExpect(jsonPath("$.data[0].lastMessage").value("안녕하세요"))
                .andExpect(jsonPath("$.data[0].lastMessageType").value("TEXT"))
                .andExpect(jsonPath("$.data[0].unreadCount").value(1));

        // 메시지 내역, 읽음 처리
        mockMvc.perform(get("/api/v1/chat/messages/room/" + roomId).header("Authorization", seller.bearer()))
                .andExpect(jsonPath("$.data[0].message").value("안녕하세요"));
        mockMvc.perform(patch("/api/v1/chat/messages/read").header("Authorization", seller.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":%d,\"readerUuid\":\"%s\"}".formatted(roomId, seller.uuid())))
                .andExpect(jsonPath("$.data.updatedCount").value(1));
        mockMvc.perform(get("/api/v1/chat/rooms").header("Authorization", seller.bearer()))
                .andExpect(jsonPath("$.data[0].unreadCount").value(0));

        // 방 상세와 resolve
        mockMvc.perform(get("/api/v1/chat/rooms/" + roomId).header("Authorization", buyer.bearer()))
                .andExpect(jsonPath("$.data.opponentUuid").value(seller.uuid()))
                .andExpect(jsonPath("$.data.productId").value(productId))
                .andExpect(jsonPath("$.data.productStatus").value("SELLING"));
        mockMvc.perform(get("/api/v1/chat/rooms/resolve").header("Authorization", buyer.bearer())
                        .param("productId", String.valueOf(productId)).param("buyerUuid", buyer.uuid())
                        .param("sellerUuid", seller.uuid()))
                .andExpect(jsonPath("$.data.exists").value(true))
                .andExpect(jsonPath("$.data.roomId").value(roomId));

        // 나가기: 내 목록에서 사라진다
        mockMvc.perform(post("/api/v1/chat/rooms/" + roomId + "/leave").header("Authorization", buyer.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"userUuid\":\"%s\"}".formatted(buyer.uuid())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/chat/rooms").header("Authorization", buyer.bearer()))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void 내_상품에는_채팅할_수_없고_구매자를_속일_수_없다() throws Exception {
        Session seller = member();
        Session other = member();
        long productId = createProduct(seller);
        mockMvc.perform(post("/api/v1/chat/rooms").header("Authorization", seller.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":%d,\"buyerUuid\":\"%s\",\"sellerUuid\":\"%s\"}"
                                .formatted(productId, seller.uuid(), seller.uuid())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("CANNOT_CHAT_WITH_SELF"));
        mockMvc.perform(post("/api/v1/chat/rooms").header("Authorization", other.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":%d,\"buyerUuid\":\"someone-else\",\"sellerUuid\":\"%s\"}"
                                .formatted(productId, seller.uuid())))
                .andExpect(status().isForbidden());
    }

    @Test
    void 남의_채팅방은_조회도_구독도_할_수_없다() throws Exception {
        Session seller = member();
        Session buyer = member();
        Session stranger = member();
        long roomId = createRoom(buyer, seller, createProduct(seller));

        mockMvc.perform(get("/api/v1/chat/rooms/" + roomId).header("Authorization", stranger.bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/chat/messages/room/" + roomId).header("Authorization", stranger.bearer()))
                .andExpect(status().isNotFound());

        // 구독 요청은 거절되므로(브로커에 등록되지 않음) 방에서 오가는 메시지를 받을 수 없다
        try (StompTestClient spy = StompTestClient.connect(port, stranger.accessToken());
                StompTestClient b = StompTestClient.connect(port, buyer.accessToken())) {
            BlockingQueue<String> spiedRoom = spy.subscribe("/topic/chat.rooms." + roomId);
            BlockingQueue<String> spiedList = spy.subscribe("/topic/chat.lists." + buyer.uuid());
            BlockingQueue<String> buyerRoom = b.subscribe("/topic/chat.rooms." + roomId);
            b.send("/app/chat.rooms." + roomId + ".send", "{\"senderUuid\":\"x\",\"message\":\"비밀\",\"type\":\"TEXT\"}");
            take(buyerRoom); // 실제로 메시지가 오갔음을 확인한 뒤
            assertThat(spiedRoom.poll(500, TimeUnit.MILLISECONDS)).isNull();
            assertThat(spiedList.poll(100, TimeUnit.MILLISECONDS)).isNull();
        }
    }

    @Test
    void 잘못된_토큰으로는_연결할_수_없다() {
        // 시간 초과가 아니라 서버의 거절(ERROR 프레임 → 연결 종료)로 실패해야 한다
        assertThatThrownBy(() -> StompTestClient.connect(port, "not-a-token"))
                .isInstanceOf(java.util.concurrent.ExecutionException.class);
    }

    @Test
    void 이미지_메시지는_URL만_허용() throws Exception {
        Session seller = member();
        Session buyer = member();
        long roomId = createRoom(buyer, seller, createProduct(seller));
        try (StompTestClient b = StompTestClient.connect(port, buyer.accessToken())) {
            BlockingQueue<String> room = b.subscribe("/topic/chat.rooms." + roomId);
            b.send("/app/chat.rooms." + roomId + ".send",
                    "{\"senderUuid\":\"x\",\"message\":\"javascript:alert(1)\",\"type\":\"IMAGE\"}");
            assertThat(take(b.errors()).at("/error/code").asText()).isEqualTo("INVALID_REQUEST");
            b.send("/app/chat.rooms." + roomId + ".send",
                    "{\"senderUuid\":\"x\",\"message\":\"https://img/c.webp\",\"type\":\"IMAGE\"}");
            assertThat(take(room).at("/message/type").asText()).isEqualTo("IMAGE");
        }
    }

    @Test
    void 모임_그룹_채팅은_참가자만_보내고_누구나_보며_접속자_수가_실시간으로_바뀐다() throws Exception {
        Session host = member();
        Session outsider = member();
        long meetupId = perform(post("/api/v1/meetups").header("Authorization", host.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"채팅 모임","description":"d","scheduledAt":"2030-01-01T05:00:00Z","maxMembers":5,
                         "location":"서울숲","locationDetail":"","thumbnailUrl":""}
                        """)).asLong();
        JsonNode room = perform(get("/api/v1/meetups/" + meetupId + "/chat/room"));
        assertThat(room.get("meetupId").asLong()).isEqualTo(meetupId);
        assertThat(room.has("eventId")).isFalse();
        assertThat(room.get("status").asText()).isEqualTo("OPEN");

        String topic = "/topic/meetups." + meetupId + ".chat";
        try (StompTestClient viewer = StompTestClient.connect(port, null);
                StompTestClient h = StompTestClient.connect(port, host.accessToken());
                StompTestClient o = StompTestClient.connect(port, outsider.accessToken())) {
            BlockingQueue<String> active = viewer.subscribe(topic + ".active");
            BlockingQueue<String> messages = viewer.subscribe(topic); // 비로그인도 읽기 가능
            assertThat(take(active).get("count").asInt()).isEqualTo(1);
            h.subscribe(topic);
            assertThat(take(active).get("count").asInt()).isEqualTo(2);
            mockMvc.perform(get("/api/v1/meetups/" + meetupId + "/chat/active-count"))
                    .andExpect(jsonPath("$.data.count").value(2));

            o.send("/app/meetups." + meetupId + ".chat.send", "{\"senderUuid\":\"x\",\"content\":\"끼워줘\",\"type\":\"TEXT\"}");
            assertThat(take(o.errors()).at("/error/code").asText()).isEqualTo("NOT_MEETUP_MEMBER");

            h.send("/app/meetups." + meetupId + ".chat.send", "{\"senderUuid\":\"x\",\"content\":\"반가워요\",\"type\":\"TEXT\"}");
            JsonNode msg = take(messages);
            assertThat(msg.get("meetupId").asLong()).isEqualTo(meetupId);
            assertThat(msg.has("eventId")).isFalse();
            assertThat(msg.get("senderUuid").asText()).isEqualTo(host.uuid());
            assertThat(msg.get("senderNickname").asText()).startsWith("채팅");
            assertThat(msg.get("content").asText()).isEqualTo("반가워요");
            assertThat(messages.poll(300, TimeUnit.MILLISECONDS)).as("참가자가 아닌 사람의 메시지는 전파되지 않음").isNull();

            h.close();
            assertThat(take(active).get("count").asInt()).isEqualTo(1);
        }

        mockMvc.perform(get("/api/v1/meetups/" + meetupId + "/chat/messages").param("limit", "50"))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].content").value("반가워요"));
    }

    @Test
    void 비로그인은_그룹_채팅에_보낼_수_없고_행사_채팅은_회원_누구나() throws Exception {
        Session member = member();
        String topic = "/topic/events.1.chat";
        try (StompTestClient anon = StompTestClient.connect(port, null);
                StompTestClient m = StompTestClient.connect(port, member.accessToken())) {
            BlockingQueue<String> messages = anon.subscribe(topic);
            anon.send("/app/events.1.chat.send", "{\"senderUuid\":\"x\",\"content\":\"익명\",\"type\":\"TEXT\"}");
            assertThat(messages.poll(500, TimeUnit.MILLISECONDS)).isNull();

            m.send("/app/events.1.chat.send", "{\"senderUuid\":\"x\",\"content\":\"행사 기대돼요\",\"type\":\"TEXT\"}");
            JsonNode msg = take(messages);
            assertThat(msg.get("eventId").asLong()).isEqualTo(1);
            assertThat(msg.has("meetupId")).isFalse();
        }
        mockMvc.perform(get("/api/v1/events/1/chat/room")).andExpect(jsonPath("$.data.eventId").value(1));
        mockMvc.perform(get("/api/v1/events/999/chat/room")).andExpect(status().isNotFound());
    }

    @Test
    void 브로커_토픽으로_직접_보내_메시지를_위조할_수_없다() throws Exception {
        Session member = member();
        try (StompTestClient viewer = StompTestClient.connect(port, null);
                StompTestClient attacker = StompTestClient.connect(port, member.accessToken())) {
            BlockingQueue<String> messages = viewer.subscribe("/topic/events.1.chat");
            attacker.send("/topic/events.1.chat",
                    "{\"id\":1,\"roomId\":1,\"eventId\":1,\"senderUuid\":\"admin\",\"senderNickname\":\"운영자\",\"content\":\"가짜\",\"createdAt\":\"x\"}");
            assertThat(messages.poll(700, TimeUnit.MILLISECONDS)).isNull();
        }
    }

    @Test
    void 같은_방을_동시에_만들어도_모두_같은_방을_받는다() throws Exception {
        Session seller = member();
        Session buyer = member();
        long productId = createProduct(seller);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Long>> calls = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> createRoom(buyer, seller, productId));
            }
            List<Long> ids = new ArrayList<>();
            for (Future<Long> f : pool.invokeAll(calls)) {
                ids.add(f.get()); // createRoom은 200이 아니면 실패한다
            }
            assertThat(ids).hasSize(8).containsOnly(ids.get(0));
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM chat_rooms WHERE product_id = ?", Long.class, productId))
                .isEqualTo(1);
    }

    @Test
    void 종료된_모임에는_보낼_수_없고_모임을_지우면_채팅방도_지워진다() throws Exception {
        Session host = member();
        long meetupId = createMeetup(host);
        perform(get("/api/v1/meetups/" + meetupId + "/chat/room"));
        jdbc.update("UPDATE meetups SET scheduled_at = '2020-01-01 10:00:00' WHERE id = ?", meetupId);
        try (StompTestClient h = StompTestClient.connect(port, host.accessToken())) {
            h.send("/app/meetups." + meetupId + ".chat.send", "{\"senderUuid\":\"x\",\"content\":\"늦었나요\",\"type\":\"TEXT\"}");
            assertThat(take(h.errors()).at("/error/code").asText()).isEqualTo("MEETUP_CLOSED");
        }
        jdbc.update("UPDATE meetups SET scheduled_at = '2030-01-01 14:00:00' WHERE id = ?", meetupId);
        mockMvc.perform(delete("/api/v1/meetups/" + meetupId).header("Authorization", host.bearer()))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM group_chat_rooms WHERE target_type = 'MEETUP' AND target_id = ?", Long.class,
                meetupId)).isZero();
    }

    @Test
    void 메시지는_1000자까지_보낼_수_있다() throws Exception {
        Session member = member();
        try (StompTestClient m = StompTestClient.connect(port, member.accessToken())) {
            BlockingQueue<String> messages = m.subscribe("/topic/events.2.chat");
            m.send("/app/events.2.chat.send", JSON.writeValueAsString(
                    java.util.Map.of("senderUuid", "x", "content", "가".repeat(1001), "type", "TEXT")));
            assertThat(take(m.errors()).at("/error/code").asText()).isEqualTo("INVALID_REQUEST");
            m.send("/app/events.2.chat.send", JSON.writeValueAsString(
                    java.util.Map.of("senderUuid", "x", "content", "가".repeat(1000), "type", "TEXT")));
            assertThat(take(messages).get("content").asText()).hasSize(1000);
        }
    }

    @Test
    void 한_세션이_같은_방을_두_번_구독해도_한_명으로_센다() throws Exception {
        String topic = "/topic/events.3.chat";
        try (StompTestClient viewer = StompTestClient.connect(port, null);
                StompTestClient other = StompTestClient.connect(port, null)) {
            BlockingQueue<String> active = viewer.subscribe(topic + ".active");
            viewer.subscribe(topic);
            assertThat(take(active).get("count").asInt()).isEqualTo(1);
            var first = other.subscribeHandle(topic);
            other.subscribe(topic);
            assertThat(take(active).get("count").asInt()).isEqualTo(2);
            first.unsubscribe(); // 같은 세션의 구독이 하나 남아 있으므로 인원은 그대로
            assertThat(active.poll(500, TimeUnit.MILLISECONDS)).isNull();
            mockMvc.perform(get("/api/v1/events/3/chat/active-count")).andExpect(jsonPath("$.data.count").value(2));
        }
    }
}
