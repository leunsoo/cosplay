package kr.llowa.server.common;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** 페이징 계약이 없는 목록 API의 서버 상한. 정렬 기준의 앞쪽(최신순 등) 최대 100건만 돌려준다. */
public final class ListLimits {

    public static final int MAX_LIST_SIZE = 100;

    private ListLimits() {
    }

    public static Pageable first() {
        return PageRequest.of(0, MAX_LIST_SIZE);
    }
}
