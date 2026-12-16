package kr.llowa.server.support;

import java.lang.reflect.Type;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

/** 프론트와 같은 방식(SockJS + STOMP)으로 실제 서버 포트에 붙는 테스트용 클라이언트. 수신한 본문은 문자열 그대로 큐에 쌓는다. */
public class StompTestClient implements AutoCloseable {

    private final StompSession session;
    private final BlockingQueue<String> errors = new LinkedBlockingQueue<>();

    private StompTestClient(StompSession session) {
        this.session = session;
    }

    public static StompTestClient connect(int port, String accessToken) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(
                new SockJsClient(List.of(new WebSocketTransport(new StandardWebSocketClient()))));
        // SockJS는 텍스트 프레임만 지원하므로 JSON으로 주고받는다(content-type 없는 브라우저 전송은 계약 테스트에서 확인)
        client.setMessageConverter(new MappingJackson2MessageConverter());
        StompHeaders connect = new StompHeaders();
        if (accessToken != null) {
            connect.add("Authorization", "Bearer " + accessToken);
        }
        StompSession session = client.connectAsync("http://localhost:" + port + "/ws/chat",
                        new WebSocketHttpHeaders(), connect, new StompSessionHandlerAdapter() { })
                .get(5, TimeUnit.SECONDS);
        StompTestClient c = new StompTestClient(session);
        if (accessToken != null) {
            c.subscribeInto("/user/queue/errors", c.errors);
        }
        return c;
    }

    public BlockingQueue<String> subscribe(String destination) throws InterruptedException {
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        subscribeInto(destination, queue);
        return queue;
    }

    /** 나중에 구독 해제(UNSUBSCRIBE)할 수 있도록 구독 핸들을 돌려준다. */
    public StompSession.Subscription subscribeHandle(String destination) throws InterruptedException {
        return subscribeInto(destination, new LinkedBlockingQueue<>());
    }

    private StompSession.Subscription subscribeInto(String destination, BlockingQueue<String> queue)
            throws InterruptedException {
        StompSession.Subscription sub = session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return JsonNode.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                queue.add(payload.toString());
            }
        });
        Thread.sleep(150); // 구독이 브로커에 등록될 시간
        return sub;
    }

    public void send(String destination, String json) {
        StompHeaders headers = new StompHeaders();
        headers.setDestination(destination);
        try {
            session.send(headers, new ObjectMapper().readTree(json));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public boolean isConnected() {
        return session.isConnected();
    }

    public BlockingQueue<String> errors() {
        return errors;
    }

    @Override
    public void close() {
        if (session.isConnected()) {
            session.disconnect();
        }
    }
}
