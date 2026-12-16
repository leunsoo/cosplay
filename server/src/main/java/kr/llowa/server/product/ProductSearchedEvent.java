package kr.llowa.server.product;

/** 로그인한 회원이 상품을 검색했을 때 발행(최근 검색어 저장용). */
public record ProductSearchedEvent(String userUuid, String keyword) {
}
