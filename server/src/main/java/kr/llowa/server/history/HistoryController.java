package kr.llowa.server.history;

import jakarta.validation.Valid;
import kr.llowa.server.auth.AuthUser;
import kr.llowa.server.common.ApiResponse;
import kr.llowa.server.history.HistoryDtos.AddRecentlyViewed;
import kr.llowa.server.history.HistoryDtos.Deleted;
import kr.llowa.server.history.HistoryDtos.KeywordDeleted;
import kr.llowa.server.history.HistoryDtos.Keywords;
import kr.llowa.server.history.HistoryDtos.KeywordsCleared;
import kr.llowa.server.history.HistoryDtos.NullDataResponse;
import kr.llowa.server.history.HistoryDtos.RecentList;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class HistoryController {

    private final HistoryService historyService;

    @PostMapping("/api/v1/recently-viewed")
    public NullDataResponse addRecentlyViewed(@AuthenticationPrincipal AuthUser me,
            @Valid @RequestBody AddRecentlyViewed req) {
        historyService.addRecentlyViewed(me.uuid(), req.uuid(), req.productId());
        return NullDataResponse.success();
    }

    @GetMapping("/api/v1/recently-viewed")
    public ApiResponse<RecentList> recentlyViewed(@AuthenticationPrincipal AuthUser me, @RequestParam String uuid) {
        return ApiResponse.success(historyService.recentlyViewed(me.uuid(), uuid));
    }

    @DeleteMapping("/api/v1/recently-viewed")
    public ApiResponse<Deleted> clearRecentlyViewed(@AuthenticationPrincipal AuthUser me, @RequestParam String uuid) {
        return ApiResponse.success(historyService.clearRecentlyViewed(me.uuid(), uuid));
    }

    @GetMapping("/api/v1/search-keywords")
    public ApiResponse<Keywords> keywords(@AuthenticationPrincipal AuthUser me, @RequestParam String uuid) {
        return ApiResponse.success(historyService.keywords(me.uuid(), uuid));
    }

    @DeleteMapping("/api/v1/search-keywords/{keywordId}")
    public ApiResponse<KeywordDeleted> deleteKeyword(@AuthenticationPrincipal AuthUser me,
            @PathVariable long keywordId, @RequestParam String uuid) {
        return ApiResponse.success(historyService.deleteKeyword(me.uuid(), uuid, keywordId));
    }

    @DeleteMapping("/api/v1/search-keywords")
    public ApiResponse<KeywordsCleared> clearKeywords(@AuthenticationPrincipal AuthUser me,
            @RequestParam String uuid) {
        return ApiResponse.success(historyService.clearKeywords(me.uuid(), uuid));
    }
}
