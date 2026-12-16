package kr.llowa.server.meetup;

import static kr.llowa.server.common.DateTimes.format;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.meetup.Meetup.MeetupCommand;
import kr.llowa.server.user.User;

/** 프론트 src/shared/api/endpoints/meetup/*.ts 와 1:1. */
public final class MeetupDtos {

    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private MeetupDtos() {
    }

    /** create-meetup.ts CreateMeetupBody. scheduledAt은 프론트가 toISOString()으로 보낸 UTC("...Z") 문자열. */
    public record MeetupRequest(
            @NotBlank @Size(max = 50) String title,
            @NotNull @Size(max = 5000) String description,
            @NotBlank String scheduledAt,
            @NotNull @Min(2) @Max(100) Integer maxMembers,
            @NotBlank @Size(max = 100) String location,
            @Size(max = 200) String locationDetail,
            @Size(max = 500) @Pattern(regexp = "(https?://.+)?") String thumbnailUrl) {

        MeetupCommand toCommand() {
            return new MeetupCommand(title, description, parseScheduledAt(scheduledAt), location,
                    blankToNull(locationDetail), maxMembers, blankToNull(thumbnailUrl));
        }
    }

    /** "2026-12-20T05:00:00.000Z" 같은 오프셋 포함 값은 서울 시각으로 바꾸고, 오프셋이 없으면 서울 시각으로 본다. */
    static LocalDateTime parseScheduledAt(String value) {
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(SEOUL).toLocalDateTime();
        } catch (DateTimeParseException e) {
            try {
                return LocalDateTime.parse(value);
            } catch (DateTimeParseException e2) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST);
            }
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    public record PresignedUrlRequest(@NotBlank @Size(max = 200) String filename) {
    }

    public record UserSummary(String uuid, String nickname, String profileImageUrl) {

        static UserSummary of(User u) {
            return new UserSummary(u.getUuid(), u.getNickname() == null ? "탈퇴한 회원" : u.getNickname(),
                    u.getProfileImageUri());
        }
    }

    public record MeetupItem(long meetupId, String title, String thumbnailUrl, String scheduledAt, String location,
            int maxMembers, int currentMembers, MeetupStatus status) {

        static MeetupItem of(Meetup m, LocalDate today) {
            return new MeetupItem(m.getId(), m.getTitle(), m.getThumbnailUrl(), format(m.getScheduledAt()),
                    m.getLocation(), m.getMaxMembers(), m.getCurrentMembers(), m.statusOn(today));
        }
    }

    public record MeetupDetail(long meetupId, UserSummary host, String title, String description, String scheduledAt,
            String location, String locationDetail, int maxMembers, int currentMembers, MeetupStatus status,
            String thumbnailUrl, String createdAt) {

        static MeetupDetail of(Meetup m, LocalDate today) {
            return new MeetupDetail(m.getId(), UserSummary.of(m.getHost()), m.getTitle(), m.getDescription(),
                    format(m.getScheduledAt()), m.getLocation(), m.getLocationDetail(), m.getMaxMembers(),
                    m.getCurrentMembers(), m.statusOn(today), m.getThumbnailUrl(), format(m.getCreatedAt()));
        }
    }

    public record Member(UserSummary user, String joinedAt) {

        static Member of(MeetupMember mm) {
            return new Member(UserSummary.of(mm.getUser()), format(mm.getJoinedAt()));
        }
    }
}
