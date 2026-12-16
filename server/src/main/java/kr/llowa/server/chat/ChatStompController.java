package kr.llowa.server.chat;

import java.security.Principal;
import kr.llowa.server.auth.StompAuth;
import kr.llowa.server.chat.ChatDtos.ListEvent;
import kr.llowa.server.chat.ChatDtos.RoomEvent;
import kr.llowa.server.chat.ChatDtos.SendPayload;
import kr.llowa.server.chat.ChatService.SentMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

/** /app/chat.rooms.{roomId}.send → 저장 → /topic/chat.rooms.{roomId} 와 두 사람의 /topic/chat.lists.{uuid} 로 전파. */
@Controller
@RequiredArgsConstructor
public class ChatStompController {

    private final ChatService chatService;
    private final SimpMessagingTemplate messaging;

    @MessageMapping("chat.rooms.{roomId}.send")
    public void send(@DestinationVariable long roomId, @Payload SendPayload payload, Principal principal) {
        String me = StompAuth.requireMember(principal).uuid();
        SentMessage sent = chatService.send(me, roomId, payload.message(), payload.type());
        messaging.convertAndSend("/topic/chat.rooms." + roomId, RoomEvent.message(sent.message()));
        messaging.convertAndSend("/topic/chat.lists." + sent.buyerUuid(), new ListEvent(roomId));
        messaging.convertAndSend("/topic/chat.lists." + sent.sellerUuid(), new ListEvent(roomId));
    }
}
