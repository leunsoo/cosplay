package kr.llowa.server.user;

/** 회원 탈퇴 직후(같은 트랜잭션 안) 발행. 찜·최근 본 상품·검색어처럼 회원에 딸린 개인 기록을 지우는 데 쓴다. */
public record UserWithdrawnEvent(User user) {
}
