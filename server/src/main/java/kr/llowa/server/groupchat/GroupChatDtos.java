package kr.llowa.server.groupchat;

import static kr.llowa.server.common.DateTimes.format;

import com.fasterxml.jackson.annotation.JsonInclude;

/** event-chat/*.ts, meetup-chat/*.ts 와 1:1. 행사면 eventId, 모임이면 meetupId만 채운다. */
public final class GroupChatDtos {

    private GroupChatDtos() {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Room(long roomId, Long eventId, Long meetupId, String status) {

        static Room of(GroupChatRoom r) {
            return new Room(r.getId(), r.getTargetType() == GroupTargetType.EVENT ? r.getTargetId() : null,
                    r.getTargetType() == GroupTargetType.MEETUP ? r.getTargetId() : null, "OPEN");
        }
    }

    /** 단체 채팅은 텍스트만 지원한다(이미지 업로드 API는 1:1 채팅 전용). */
    static final String TEXT = "TEXT";

    /** senderProfileImageUri는 null이어도 키를 보낸다(스키마가 nullable). eventId/meetupId만 생략. */
    public record Message(long id, long roomId, @JsonInclude(JsonInclude.Include.NON_NULL) Long eventId,
            @JsonInclude(JsonInclude.Include.NON_NULL) Long meetupId, String senderUuid, String senderNickname,
            String senderProfileImageUri, String content, String type, String createdAt) {

        static Message of(GroupChatMessage m) {
            GroupChatRoom r = m.getRoom();
            var s = m.getSender();
            return new Message(m.getId(), r.getId(),
                    r.getTargetType() == GroupTargetType.EVENT ? r.getTargetId() : null,
                    r.getTargetType() == GroupTargetType.MEETUP ? r.getTargetId() : null,
                    s.getUuid(), s.getNickname() == null ? "탈퇴한 회원" : s.getNickname(), s.getProfileImageUri(),
                    m.getContent(), TEXT, format(m.getCreatedAt()));
        }
    }

    public record ActiveCount(int count) {
    }

    /** STOMP /app/{events|meetups}.{id}.chat.send 본문(use-group-chat.ts GroupChatSendPayload). */
    public record SendPayload(String senderUuid, String content, String type) {
    }
}
