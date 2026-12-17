package kr.llowa.server.history;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.history.HistoryDtos.Deleted;
import kr.llowa.server.history.HistoryDtos.Keyword;
import kr.llowa.server.history.HistoryDtos.KeywordDeleted;
import kr.llowa.server.history.HistoryDtos.Keywords;
import kr.llowa.server.history.HistoryDtos.KeywordsCleared;
import kr.llowa.server.history.HistoryDtos.RecentList;
import kr.llowa.server.history.HistoryDtos.RecentProduct;
import kr.llowa.server.product.ProductRepository;
import kr.llowa.server.product.ProductSearchedEvent;
import kr.llowa.server.product.ProductStatus;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserService;
import kr.llowa.server.user.UserWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 최근 본 상품(최대 20개)과 최근 검색어(최대 10개). 같은 항목은 시각만 갱신하고, 한도를 넘으면 가장 오래된 것부터 지운다.
 * ?uuid= 와 본문 uuid는 프론트 호환용이며 로그인한 본인과 같아야 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HistoryService {

    static final int RECENT_LIMIT = 20;
    static final int KEYWORD_LIMIT = 10;

    private final RecentlyViewedRepository recentRepository;
    private final SearchKeywordRepository keywordRepository;
    private final ProductRepository productRepository;
    private final UserService userService;
    private final Clock clock;
    private final TransactionTemplate tx;

    @Transactional
    public void addRecentlyViewed(String me, String uuid, long productId) {
        User user = self(me, uuid);
        if (!productRepository.existsByIdAndStatusNot(productId, ProductStatus.DELETED)) {
            throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        recentRepository.upsert(user.getId(), productId, LocalDateTime.now(clock));
        List<Long> overflow = recentRepository.findIdsNewestFirst(user, PageRequest.of(1, RECENT_LIMIT));
        if (!overflow.isEmpty()) {
            recentRepository.deleteByIds(overflow);
        }
    }

    @Transactional(readOnly = true)
    public RecentList recentlyViewed(String me, String uuid) {
        List<RecentProduct> products = recentRepository.findRecent(self(me, uuid), PageRequest.of(0, RECENT_LIMIT))
                .stream().map(RecentProduct::of).toList();
        return new RecentList(products, products.size());
    }

    @Transactional
    public Deleted clearRecentlyViewed(String me, String uuid) {
        return new Deleted(recentRepository.deleteAllByUser(self(me, uuid)));
    }

    /** 로그인한 회원이 상품을 검색하면 호출된다(첫 페이지만). */
    @Transactional
    public void recordKeyword(String me, String keyword) {
        String normalized = keyword.strip().replaceAll("\\s+", " ");
        if (normalized.isEmpty()) {
            return;
        }
        User user = userService.getActive(me);
        keywordRepository.upsert(user.getId(), normalized, LocalDateTime.now(clock));
        List<Long> overflow = keywordRepository.findIdsNewestFirst(user, PageRequest.of(1, KEYWORD_LIMIT));
        if (!overflow.isEmpty()) {
            keywordRepository.deleteByIds(overflow);
        }
    }

    @Transactional(readOnly = true)
    public Keywords keywords(String me, String uuid) {
        return new Keywords(keywordRepository.findRecent(self(me, uuid), PageRequest.of(0, KEYWORD_LIMIT))
                .stream().map(Keyword::of).toList());
    }

    /** 남의 검색어 id를 넣으면 지워지지 않고 404(존재 여부도 드러내지 않음). */
    @Transactional
    public KeywordDeleted deleteKeyword(String me, String uuid, long keywordId) {
        if (keywordRepository.deleteOne(keywordId, self(me, uuid)) == 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return new KeywordDeleted("삭제되었습니다.", keywordId);
    }

    @Transactional
    public KeywordsCleared clearKeywords(String me, String uuid) {
        keywordRepository.deleteAllByUser(self(me, uuid));
        return new KeywordsCleared("전체 삭제되었습니다.");
    }

    /**
     * 검색어 저장은 별도 트랜잭션으로 하고, 실패해도(예: 방금 탈퇴한 회원의 토큰) 검색 응답은 정상으로 돌려준다.
     * (같은 클래스 안 호출이라 recordKeyword의 @Transactional이 적용되지 않으므로 TransactionTemplate을 쓴다.)
     */
    @EventListener
    public void onProductSearched(ProductSearchedEvent event) {
        try {
            tx.executeWithoutResult(s -> recordKeyword(event.userUuid(), event.keyword()));
        } catch (RuntimeException e) {
            log.warn("최근 검색어 저장 실패: {}", e.getMessage());
        }
    }

    @EventListener
    public void onWithdrawn(UserWithdrawnEvent event) {
        recentRepository.deleteAllByUser(event.user());
        keywordRepository.deleteAllByUser(event.user());
    }

    private User self(String me, String uuid) {
        if (!me.equals(uuid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return userService.getActive(me);
    }
}
