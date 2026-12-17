package kr.llowa.server.meetup;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 모임 날짜가 지나면(해당 날짜 23:59:59 이후) 종료. 프론트 favorite-meetup/model/mapper.ts 의 판단 기준과 같다.
 * 상세 스키마에는 UPCOMING도 있지만 목록 스키마가 ONGOING/CLOSED만 허용하므로 두 값만 쓴다.
 */
public enum MeetupStatus {
    ONGOING, CLOSED;

    public static MeetupStatus of(LocalDateTime scheduledAt, LocalDate today) {
        return scheduledAt.toLocalDate().isBefore(today) ? CLOSED : ONGOING;
    }
}
