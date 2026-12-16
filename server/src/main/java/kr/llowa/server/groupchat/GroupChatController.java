package kr.llowa.server.groupchat;

import java.security.Principal;
import java.util.List;
import kr.llowa.server.auth.StompAuth;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.groupchat.GroupChatDtos.ActiveCount;
import kr.llowa.server.groupchat.GroupChatDtos.Message;
import kr.llowa.server.groupchat.GroupChatDtos.Room;
import kr.llowa.server.groupchat.GroupChatDtos.SendPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 행사·모임 그룹 채팅. REST(방·메시지·접속자 수)는 누구나 조회, 메시지 전송(STOMP)은 회원만.
 * 경로의 {target}은 events 또는 meetups.
 */
@RestController
@RequiredArgsConstructor
public class GroupChatController {

    private final GroupChatService groupChatService;
    private final ActiveSubscriberRegistry registry;
    private final SimpMessagingTemplate messaging;

    @GetMapping("/api/v1/{target:events|meetups}/{id}/chat/room")
    public ApiResponse<Room> room(@PathVariable String target, @PathVariable long id) {
        return ApiResponse.success(groupChatService.room(GroupTargetType.fromPath(target), id));
    }

    @GetMapping("/api/v1/{target:events|meetups}/{id}/chat/messages")
    public ApiResponse<List<Message>> messages(@PathVariable String target, @PathVariable long id,
            @RequestParam(required = false) Long before, @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.success(groupChatService.messages(GroupTargetType.fromPath(target), id, before, limit));
    }

    @GetMapping("/api/v1/{target:events|meetups}/{id}/chat/active-count")
    public ApiResponse<ActiveCount> activeCount(@PathVariable String target, @PathVariable long id) {
        return ApiResponse.success(new ActiveCount(registry.count(GroupTargetType.fromPath(target), id)));
    }

    @MessageMapping("{target:events|meetups}.{id}.chat.send")
    public void send(@DestinationVariable String target, @DestinationVariable long id, @Payload SendPayload payload,
            Principal principal) {
        String me = StompAuth.requireMember(principal).uuid();
        GroupTargetType type = GroupTargetType.fromPath(target);
        Message saved = groupChatService.send(me, type, id, payload.content());
        messaging.convertAndSend(type.roomTopic(id), saved);
    }
}
