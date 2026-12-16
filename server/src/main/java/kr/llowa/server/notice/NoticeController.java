package kr.llowa.server.notice;

import java.util.List;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.notice.NoticeService.NoticeDetail;
import kr.llowa.server.notice.NoticeService.NoticeSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notices")
public class NoticeController {

    private final NoticeService noticeService;

    @GetMapping
    public ApiResponse<List<NoticeSummary>> getNotices() {
        return ApiResponse.success(noticeService.getNotices());
    }

    @GetMapping("/{noticeId}")
    public ApiResponse<NoticeDetail> getNotice(@PathVariable long noticeId) {
        return ApiResponse.success(noticeService.getNotice(noticeId));
    }
}
