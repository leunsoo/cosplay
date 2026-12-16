package kr.llowa.server.event;

import java.time.LocalDate;

public enum EventStatus {
    UPCOMING, ONGOING, CLOSED;

    /** 저장하지 않고 조회 시점의 날짜로 계산한다. 배치로 상태를 갱신할 필요가 없다. */
    public static EventStatus of(LocalDate startDate, LocalDate endDate, LocalDate today) {
        if (today.isBefore(startDate)) {
            return UPCOMING;
        }
        if (today.isAfter(endDate)) {
            return CLOSED;
        }
        return ONGOING;
    }
}
