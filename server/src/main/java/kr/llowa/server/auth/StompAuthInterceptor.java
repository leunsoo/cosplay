package kr.llowa.server.auth;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kr.llowa.server.chat.ChatService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * STOMP 인증·인가.
 * - CONNECT: Authorization: Bearer {accessToken} 헤더가 있으면 검증해 세션 사용자로 둔다(없으면 익명 연결, 그룹 채팅 읽기만 가능).
 *   토큰이 있는데 무효면 ERROR 프레임을 보내 연결을 거절한다(서버는 ERROR 뒤 세션을 닫는다).
 *   setPreserveReceiveOrder 사용 시 인터셉터 예외는 클라이언트에 전달되지 않으므로, CONNECT 거절은 직접 ERROR를 보낸다.
 * - SUBSCRIBE: 1:1 채팅방은 참여자만, 내 채팅 목록 토픽은 본인만, 그룹 채팅 토픽은 누구나. 그 밖의 경로는 거절.
 * - SEND: /app/** 만 허용(브로커 토픽으로 직접 보내 위조하는 것 차단). 회원 여부는 각 @MessageMapping에서 확인.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private static final Pattern PRODUCT_ROOM = Pattern.compile("^/topic/chat\\.rooms\\.(\\d+)$");
    private static final Pattern CHAT_LIST = Pattern.compile("^/topic/chat\\.lists\\.([\\w-]+)$");
    private static final Pattern GROUP_TOPIC = Pattern.compile("^/topic/(events|meetups)\\.\\d+\\.chat(\\.active)?$");

    private final JwtProvider jwtProvider;
    private final ChatService chatService;
    private final MessageChannel clientOutboundChannel;

    public StompAuthInterceptor(JwtProvider jwtProvider, @Lazy ChatService chatService,
            @Lazy @Qualifier("clientOutboundChannel") MessageChannel clientOutboundChannel) {
        this.jwtProvider = jwtProvider;
        this.chatService = chatService;
        this.clientOutboundChannel = clientOutboundChannel;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        switch (accessor.getCommand()) {
            case CONNECT -> {
                String error = authenticate(accessor);
                if (error != null) {
                    rejectConnect(accessor, error);
                    return null; // CONNECT를 처리하지 않는다(CONNECTED 미발송)
                }
            }
            case SUBSCRIBE -> authorizeSubscribe(accessor);
            case SEND -> {
                // 클라이언트가 /topic/** 으로 직접 SEND하면 SimpleBroker가 그대로 전파해 메시지를 위조할 수 있다.
                // 애플리케이션 경로(/app/**)만 허용하고, 회원 여부는 각 @MessageMapping에서 확인한다
                // (여기서 거절하면 연결 자체가 끊겨 비로그인 사용자의 그룹 채팅 읽기까지 끊기므로).
                String dest = accessor.getDestination();
                if (dest == null || !dest.startsWith("/app/")) {
                    throw new MessageDeliveryException("보낼 수 없는 경로입니다: " + dest);
                }
            }
            default -> {
            }
        }
        return message;
    }

    /** 성공(또는 익명)이면 null, 실패면 거절 사유. */
    private String authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || header.isBlank()) {
            return null;
        }
        if (!header.startsWith("Bearer ")) {
            return "잘못된 인증 헤더입니다.";
        }
        var user = jwtProvider.parse(header.substring(7));
        if (user.isEmpty()) {
            return "유효하지 않은 토큰입니다.";
        }
        accessor.setUser(new UsernamePasswordAuthenticationToken(user.get(), null,
                List.of(new SimpleGrantedAuthority(user.get().role().authority()))));
        return null;
    }

    private void rejectConnect(StompHeaderAccessor connect, String reason) {
        StompHeaderAccessor error = StompHeaderAccessor.create(StompCommand.ERROR);
        error.setMessage("UNAUTHORIZED: " + reason);
        error.setSessionId(connect.getSessionId());
        clientOutboundChannel.send(MessageBuilder.createMessage(new byte[0], error.getMessageHeaders()));
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        String dest = accessor.getDestination();
        if (dest == null) {
            throw new MessageDeliveryException("구독 경로가 없습니다.");
        }
        if (GROUP_TOPIC.matcher(dest).matches()) {
            return;
        }
        AuthUser user = StompAuth.userOf(accessor.getUser());
        Matcher room = PRODUCT_ROOM.matcher(dest);
        if (room.matches()) {
            if (user == null || !chatService.isParticipant(user.uuid(), Long.parseLong(room.group(1)))) {
                throw new MessageDeliveryException("채팅방 참여자만 구독할 수 있습니다.");
            }
            return;
        }
        Matcher list = CHAT_LIST.matcher(dest);
        if (list.matches()) {
            if (user == null || !user.uuid().equals(list.group(1))) {
                throw new MessageDeliveryException("본인 채팅 목록만 구독할 수 있습니다.");
            }
            return;
        }
        if (dest.startsWith("/user/queue/errors") && user != null) {
            return;
        }
        throw new MessageDeliveryException("구독할 수 없는 경로입니다: " + dest);
    }
}
