package kr.llowa.server.qna;

import jakarta.validation.Valid;
import java.util.List;
import kr.llowa.server.auth.AuthUser;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.qna.QnaDtos.CreateRequest;
import kr.llowa.server.qna.QnaDtos.Detail;
import kr.llowa.server.qna.QnaDtos.Summary;
import kr.llowa.server.qna.QnaDtos.UpdateRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 작성·수정·삭제 응답 data는 글 ID 문자열(create-qna.ts 등의 ApiResponse<string>). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/qna-posts")
public class QnaController {

    private final QnaService qnaService;

    @GetMapping
    public ApiResponse<List<Summary>> list() {
        return ApiResponse.success(qnaService.list());
    }

    @GetMapping("/{id}")
    public ApiResponse<Detail> detail(@PathVariable long id) {
        return ApiResponse.success(qnaService.detail(id));
    }

    @PostMapping
    public ApiResponse<String> create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateRequest req) {
        return ApiResponse.success(String.valueOf(qnaService.create(me.uuid(), req)));
    }

    @PutMapping
    public ApiResponse<String> update(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody UpdateRequest req) {
        return ApiResponse.success(String.valueOf(qnaService.update(me.uuid(), req)));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<String> delete(@AuthenticationPrincipal AuthUser me, @PathVariable long id) {
        return ApiResponse.success(String.valueOf(qnaService.delete(me.uuid(), id)));
    }
}
