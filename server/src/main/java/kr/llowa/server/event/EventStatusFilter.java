package kr.llowa.server.event;

/** 목록 조회 파라미터. 프론트의 EventStatusParam('ALL' | 'UPCOMING' | 'ONGOING' | 'CLOSED')과 같다. */
public enum EventStatusFilter {
    ALL, UPCOMING, ONGOING, CLOSED
}
