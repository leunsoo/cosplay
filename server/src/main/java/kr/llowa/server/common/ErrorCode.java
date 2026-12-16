package kr.llowa.server.common;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 주소를 찾을 수 없습니다."),
    EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "행사를 찾을 수 없습니다."),
    NOTICE_NOT_FOUND(HttpStatus.NOT_FOUND, "공지사항을 찾을 수 없습니다."),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다."),
    MEETUP_NOT_FOUND(HttpStatus.NOT_FOUND, "모임을 찾을 수 없습니다."),
    MEETUP_FULL(HttpStatus.CONFLICT, "모집 인원이 다 찼습니다."),
    MEETUP_CLOSED(HttpStatus.CONFLICT, "이미 종료된 모임입니다."),
    ALREADY_JOINED(HttpStatus.CONFLICT, "이미 참여한 모임입니다."),
    NOT_JOINED(HttpStatus.CONFLICT, "참여하지 않은 모임입니다."),
    HOST_CANNOT_LEAVE(HttpStatus.CONFLICT, "주최자는 모임을 나갈 수 없습니다. 모임을 삭제해 주세요."),
    MAX_MEMBERS_TOO_SMALL(HttpStatus.CONFLICT, "최대 인원은 현재 참여 인원보다 적을 수 없습니다."),
    CHAT_ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "채팅방을 찾을 수 없습니다."),
    CANNOT_CHAT_WITH_SELF(HttpStatus.BAD_REQUEST, "내 상품에는 채팅을 시작할 수 없습니다."),
    NOT_MEETUP_MEMBER(HttpStatus.FORBIDDEN, "모임 참가자만 채팅할 수 있습니다."),
    QNA_NOT_FOUND(HttpStatus.NOT_FOUND, "문의글을 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
    ALREADY_REGISTERED(HttpStatus.CONFLICT, "이미 회원가입을 마친 계정입니다."),
    DUPLICATE_NICKNAME(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
    INVALID_UPLOAD_URL(HttpStatus.FORBIDDEN, "업로드 URL이 만료되었거나 올바르지 않습니다."),
    FILE_NOT_FOUND(HttpStatus.NOT_FOUND, "파일을 찾을 수 없습니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;
}
