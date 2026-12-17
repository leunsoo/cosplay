package kr.llowa.server.groupchat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import kr.llowa.server.groupchat.GroupChatDtos.ActiveCount;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

/**
 * 그룹 채팅방(/topic/{events|meetups}.{id}.chat)을 구독 중인 WebSocket 세션 수 = "지금 접속 중" 인원.
 * 구독·구독 해제·연결 끊김 때마다 다시 세서 /topic/....chat.active 로 {count}를 보낸다.
 * 서버 한 대 기준의 메모리 집계다(여러 대로 늘리면 Redis 등 외부 브로커로 옮겨야 함, README 참고).
 */
@Component
public class ActiveSubscriberRegistry {

    private static final Pattern ROOM_TOPIC = Pattern.compile("^/topic/(events|meetups)\\.(\\d+)\\.chat$");

    /** 세션 ID + 구독 ID → 방 토픽. UNSUBSCRIBE 프레임에는 destination이 없어서 기억해 둔다. 이 맵이 유일한 원본이다 */
    private final Map<String, String> topicBySubscription = new HashMap<>();

    private final SimpMessagingTemplate messaging;

    public ActiveSubscriberRegistry(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    public synchronized int count(GroupTargetType type, long targetId) {
        return countOf(type.roomTopic(targetId));
    }

    @EventListener
    public synchronized void onSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor h = StompHeaderAccessor.wrap(event.getMessage());
        String topic = h.getDestination();
        if (topic == null || !ROOM_TOPIC.matcher(topic).matches()) {
            return;
        }
        int before = countOf(topic);
        topicBySubscription.put(key(h.getSessionId(), h.getSubscriptionId()), topic);
        broadcastIfChanged(topic, before);
    }

    @EventListener
    public synchronized void onUnsubscribe(SessionUnsubscribeEvent event) {
        StompHeaderAccessor h = StompHeaderAccessor.wrap(event.getMessage());
        String k = key(h.getSessionId(), h.getSubscriptionId());
        String topic = topicBySubscription.get(k);
        if (topic != null) {
            int before = countOf(topic);
            topicBySubscription.remove(k);
            broadcastIfChanged(topic, before);
        }
    }

    @EventListener
    public synchronized void onDisconnect(SessionDisconnectEvent event) {
        String prefix = event.getSessionId() + ":";
        Map<String, Integer> before = new HashMap<>();
        topicBySubscription.forEach((k, topic) -> {
            if (k.startsWith(prefix)) {
                before.putIfAbsent(topic, countOf(topic));
            }
        });
        topicBySubscription.keySet().removeIf(k -> k.startsWith(prefix));
        before.forEach(this::broadcastIfChanged);
    }

    /** 같은 세션이 같은 방을 여러 번 구독해도 한 명으로 센다(구독 하나만 해제하면 인원은 그대로). */
    private int countOf(String topic) {
        Set<String> sessions = new HashSet<>();
        topicBySubscription.forEach((k, t) -> {
            if (t.equals(topic)) {
                sessions.add(k.substring(0, k.indexOf(':')));
            }
        });
        return sessions.size();
    }

    private void broadcastIfChanged(String topic, int before) {
        int now = countOf(topic);
        if (now != before) {
            messaging.convertAndSend(topic + ".active", new ActiveCount(now));
        }
    }

    private static String key(String sessionId, String subscriptionId) {
        return sessionId + ":" + subscriptionId;
    }
}
