package kr.llowa.server.history;

import static kr.llowa.server.common.DateTimes.format;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
import kr.llowa.server.product.Product;
import kr.llowa.server.product.ProductStatus;

/** src/shared/api/endpoints/recently-viewed/*.ts, search-keywords/*.ts 와 1:1. */
public final class HistoryDtos {

    private HistoryDtos() {
    }

    public record AddRecentlyViewed(@NotBlank String uuid, @NotNull @Positive Long productId) {
    }

    public record RecentProduct(long id, String title, int price, String mainImageUrl, String viewedAt,
            ProductStatus status) {

        static RecentProduct of(RecentlyViewed r) {
            Product p = r.getProduct();
            return new RecentProduct(p.getId(), p.getTitle(), p.getPrice(), p.getMainImageUrl(),
                    format(r.getViewedAt()), p.getStatus());
        }
    }

    public record RecentList(List<RecentProduct> products, long totalCount) {
    }

    public record Deleted(long deletedCount) {
    }

    public record Keyword(long id, String keyword, String searchedAt) {

        static Keyword of(SearchKeyword k) {
            return new Keyword(k.getId(), k.getKeyword(), format(k.getSearchedAt()));
        }
    }

    public record Keywords(List<Keyword> keywords) {
    }

    public record KeywordDeleted(String message, long deletedKeywordId) {
    }

    public record KeywordsCleared(String message) {
    }

    /**
     * add-recently-viewed.ts는 data를 z.null()로 검증하므로 "data": null 키가 있어야 한다.
     * 공통 ApiResponse는 null 필드를 생략하므로 이 응답만 별도 모양으로 보낸다.
     */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record NullDataResponse(String status, String message, Object data) {

        static NullDataResponse success() {
            return new NullDataResponse("SUCCESS", "성공", null);
        }
    }
}
