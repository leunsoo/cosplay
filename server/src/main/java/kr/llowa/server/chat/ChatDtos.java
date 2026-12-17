package kr.llowa.server.chat;

import static kr.llowa.server.common.DateTimes.format;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import kr.llowa.server.user.User;

/** 프론트 src/shared/api/endpoints/product-chat/*.ts 와 1:1. */
public final class ChatDtos {

    private ChatDtos() {
    }

    static String nickname(User u) {
        return u.getNickname() == null ? "탈퇴한 회원" : u.getNickname();
    }

    public record CreateRoomRequest(@NotNull @Positive Long productId, @NotBlank String buyerUuid,
            @NotBlank String sellerUuid) {
    }

    public record RoomCreated(long id, long productId, String buyerUuid, String sellerUuid, String createdAt,
            String updatedAt) {

        static RoomCreated of(ChatRoom r) {
            return new RoomCreated(r.getId(), r.getProduct().getId(), r.getBuyer().getUuid(), r.getSeller().getUuid(),
                    format(r.getCreatedAt()), format(r.getUpdatedAt()));
        }
    }

    public record RoomSummary(long roomId, String opponentNickname, String opponentProfileImageUri,
            String productPhotoUrl, String productTitle, String lastMessage, MessageType lastMessageType,
            long unreadCount) {
    }

    public record RoomDetail(long roomId, String opponentNickname, String opponentProfileImageUri, String opponentUuid,
            long productId, String productPhotoUrl, String productTitle, int productPrice, String productStatus) {

        static RoomDetail of(ChatRoom r, String me) {
            User o = r.opponentOf(me);
            return new RoomDetail(r.getId(), nickname(o), o.getProfileImageUri(), o.getUuid(), r.getProduct().getId(),
                    r.getProduct().getMainImageUrl(), r.getProduct().getTitle(), r.getProduct().getPrice(),
                    r.getProduct().getStatus().name());
        }
    }

    public record Resolve(boolean exists, Long roomId) {
    }

    public record Message(long id, long roomId, String senderUuid, String message, MessageType type, boolean isRead,
            String createdAt) {

        static Message of(ChatMessage m) {
            return new Message(m.getId(), m.getRoom().getId(), m.getSender().getUuid(), m.getMessage(), m.getType(),
                    m.isRead(), format(m.getCreatedAt()));
        }
    }

    public record ReadRequest(@NotNull Long roomId, @NotBlank String readerUuid) {
    }

    public record ReadResult(long roomId, String readerUuid, int updatedCount) {
    }

    public record ImageUploadRequest(@NotBlank @Size(max = 200) String filename) {
    }

    /** STOMP /app/chat.rooms.{roomId}.send 본문(product-chat-stomp.ts StompMessagePayloadSchema). senderUuid는 무시하고 인증된 회원을 쓴다. */
    public record SendPayload(String senderUuid, String message, MessageType type) {
    }

    /** STOMP /topic/chat.rooms.{roomId} 로 보내는 본문(StompReceivePayloadSchema). read 필드는 null이어야 한다. */
    public record RoomEvent(String type, Object read, Message message) {

        static RoomEvent message(Message m) {
            return new RoomEvent("MESSAGE", null, m);
        }
    }

    /** /topic/chat.lists.{uuid}: 프론트는 내용과 상관없이 목록을 다시 불러온다. */
    public record ListEvent(long roomId) {
    }
}
