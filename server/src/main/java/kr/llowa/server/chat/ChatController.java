package kr.llowa.server.chat;

import jakarta.validation.Valid;
import java.util.List;
import kr.llowa.server.auth.AuthUser;
import kr.llowa.server.chat.ChatDtos.CreateRoomRequest;
import kr.llowa.server.chat.ChatDtos.ImageUploadRequest;
import kr.llowa.server.chat.ChatDtos.ListEvent;
import kr.llowa.server.chat.ChatDtos.Message;
import kr.llowa.server.chat.ChatDtos.ReadRequest;
import kr.llowa.server.chat.ChatDtos.ReadResult;
import kr.llowa.server.chat.ChatDtos.Resolve;
import kr.llowa.server.chat.ChatDtos.RoomCreated;
import kr.llowa.server.chat.ChatDtos.RoomDetail;
import kr.llowa.server.chat.ChatDtos.RoomSummary;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.storage.UploadUrlIssuer;
import kr.llowa.server.storage.UploadUrlIssuer.UploadUrl;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 상품 거래 채팅 REST. 프론트가 쿼리·본문에 userUuid/readerUuid를 함께 보내지만 권한은 JWT 회원으로만 판단한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/chat")
public class ChatController {

    private final ChatService chatService;
    private final UploadUrlIssuer uploadUrlIssuer;
    private final SimpMessagingTemplate messaging;

    @PostMapping("/rooms")
    public ApiResponse<RoomCreated> create(@AuthenticationPrincipal AuthUser me,
            @Valid @RequestBody CreateRoomRequest req) {
        return ApiResponse.success(chatService.create(me.uuid(), req.productId(), req.buyerUuid(), req.sellerUuid()));
    }

    @GetMapping("/rooms")
    public ApiResponse<List<RoomSummary>> list(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.success(chatService.list(me.uuid()));
    }

    @GetMapping("/rooms/resolve")
    public ApiResponse<Resolve> resolve(@AuthenticationPrincipal AuthUser me, @RequestParam long productId,
            @RequestParam String buyerUuid, @RequestParam String sellerUuid) {
        return ApiResponse.success(chatService.resolve(me.uuid(), productId, buyerUuid, sellerUuid));
    }

    @GetMapping("/rooms/{roomId}")
    public ApiResponse<RoomDetail> detail(@AuthenticationPrincipal AuthUser me, @PathVariable long roomId) {
        return ApiResponse.success(chatService.detail(me.uuid(), roomId));
    }

    @PostMapping("/rooms/{roomId}/leave")
    public ApiResponse<Void> leave(@AuthenticationPrincipal AuthUser me, @PathVariable long roomId) {
        chatService.leave(me.uuid(), roomId);
        return ApiResponse.success(null);
    }

    @GetMapping("/messages/room/{roomId}")
    public ApiResponse<List<Message>> messages(@AuthenticationPrincipal AuthUser me, @PathVariable long roomId,
            @RequestParam(required = false) Long before) {
        return ApiResponse.success(chatService.messages(me.uuid(), roomId, before));
    }

    @PatchMapping("/messages/read")
    public ApiResponse<ReadResult> read(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ReadRequest req) {
        if (!me.uuid().equals(req.readerUuid())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        int updated = chatService.markRead(me.uuid(), req.roomId());
        // 읽음 처리로 안 읽은 수가 바뀌었으니 내 채팅 목록을 갱신시킨다
        messaging.convertAndSend("/topic/chat.lists." + me.uuid(), new ListEvent(req.roomId()));
        return ApiResponse.success(new ReadResult(req.roomId(), req.readerUuid(), updated));
    }

    @PostMapping("/messages/image-upload-url")
    public ApiResponse<UploadUrl> imageUploadUrl(@Valid @RequestBody ImageUploadRequest req) {
        return ApiResponse.success(uploadUrlIssuer.issue("chat", req.filename()));
    }
}
