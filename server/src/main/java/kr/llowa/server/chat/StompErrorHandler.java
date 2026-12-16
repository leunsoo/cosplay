package kr.llowa.server.chat;

import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.ControllerAdvice;

/** @MessageMapping 처리 중 오류는 보낸 사람에게만 /user/queue/errors 로 ApiResponse 에러 봉투를 보낸다. */
@Slf4j
@ControllerAdvice
public class StompErrorHandler {

    @MessageExceptionHandler(BusinessException.class)
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ApiResponse<Void> business(BusinessException e) {
        return ApiResponse.error(e.getErrorCode(), null);
    }

    @MessageExceptionHandler(Exception.class)
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public ApiResponse<Void> unexpected(Exception e) {
        log.error("STOMP message handling failed", e);
        return ApiResponse.error(ErrorCode.INTERNAL_ERROR, null);
    }
}
