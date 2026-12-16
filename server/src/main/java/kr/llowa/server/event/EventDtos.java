package kr.llowa.server.event;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 응답 필드는 프론트 Zod 스키마(EventDTOSchema, EventDetailDTOSchema)와 1:1로 맞춘다. */
public final class EventDtos {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private EventDtos() {
    }

    public record EventSummary(
            long eventId, String title, String thumbnailUrl, String startDate, String endDate,
            String location, int price, EventStatus status, String category) {

        static EventSummary of(Event e, LocalDate today) {
            return new EventSummary(e.getId(), e.getTitle(), e.getThumbnailUrl(),
                    e.getStartDate().toString(), e.getEndDate().toString(), e.getLocation(),
                    e.getPrice(), e.statusOn(today), e.getCategory());
        }
    }

    public record Uploader(String uuid, String nickname, String profileImageUrl) {
    }

    public record Schedule(String content, String date, String time) {

        static Schedule of(EventSchedule s) {
            return new Schedule(s.getContent(), s.getDate().toString(), s.getTime().format(TIME));
        }
    }

    public record EventDetail(
            long eventId, String title, String description, String thumbnailUrl, String startDate,
            EventStatus status, int price, String endDate, String location, String locationDetail,
            Uploader uploader, String category, boolean recommended, List<Schedule> schedules) {

        static EventDetail of(Event e, LocalDate today) {
            // 행사는 운영자가 등록한다. 사용자 등록 기능이 생기기 전까지 uploader는 null.
            return new EventDetail(e.getId(), e.getTitle(), e.getDescription(), e.getThumbnailUrl(),
                    e.getStartDate().toString(), e.statusOn(today), e.getPrice(), e.getEndDate().toString(),
                    e.getLocation(), e.getLocationDetail(), null, e.getCategory(), e.isRecommended(),
                    e.getSchedules().stream().map(Schedule::of).toList());
        }
    }
}
