package kr.llowa.server.meetup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import kr.llowa.server.common.BaseTimeEntity;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.user.User;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "meetups")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Meetup extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "host_id")
    private User host;

    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;
    private LocalDateTime scheduledAt;
    private String location;
    private String locationDetail;
    private int maxMembers;
    /** 목록에서 회원 수를 세는 쿼리를 피하려고 비정규화한 값. 참가/탈퇴 시 행 잠금 안에서만 바꾼다. */
    private int currentMembers;
    private String thumbnailUrl;

    public static Meetup create(User host, MeetupCommand c) {
        Meetup m = new Meetup();
        m.host = host;
        m.currentMembers = 1; // 주최자
        m.apply(c);
        return m;
    }

    public void update(MeetupCommand c) {
        if (c.maxMembers() < currentMembers) {
            throw new BusinessException(ErrorCode.MAX_MEMBERS_TOO_SMALL);
        }
        apply(c);
    }

    private void apply(MeetupCommand c) {
        this.title = c.title();
        this.description = c.description();
        this.scheduledAt = c.scheduledAt();
        this.location = c.location();
        this.locationDetail = c.locationDetail();
        this.maxMembers = c.maxMembers();
        this.thumbnailUrl = c.thumbnailUrl();
    }

    public MeetupStatus statusOn(LocalDate today) {
        return MeetupStatus.of(scheduledAt, today);
    }

    public boolean isHostedBy(String uuid) {
        return host.getUuid().equals(uuid);
    }

    void addMember(LocalDate today) {
        if (statusOn(today) == MeetupStatus.CLOSED) {
            throw new BusinessException(ErrorCode.MEETUP_CLOSED);
        }
        if (currentMembers >= maxMembers) {
            throw new BusinessException(ErrorCode.MEETUP_FULL);
        }
        currentMembers++;
    }

    void removeMember() {
        currentMembers--;
    }

    public record MeetupCommand(String title, String description, LocalDateTime scheduledAt, String location,
            String locationDetail, int maxMembers, String thumbnailUrl) {
    }
}
