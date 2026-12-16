package kr.llowa.server.common;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 프론트엔드의 ApiResponse<T> (src/shared/api/response.ts)와 같은 모양의 공통 응답.
 * 프론트는 data 필드만 Zod로 검증하므로, 모든 엔드포인트가 이 형태를 지켜야 한다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(String status, String message, T data, ErrorBody error) {

    public record ErrorBody(String code, Object details) {
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>("SUCCESS", "성공", data, null);
    }

    public static ApiResponse<Void> error(ErrorCode code, Object details) {
        return new ApiResponse<>("ERROR", code.getMessage(), null, new ErrorBody(code.name(), details));
    }
}
