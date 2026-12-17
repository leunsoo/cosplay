package kr.llowa.server.meetup;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import kr.llowa.server.common.BusinessException;
import kr.llowa.server.common.ErrorCode;
import kr.llowa.server.common.ListLimits;
import kr.llowa.server.groupchat.GroupChatRoomRepository;
import kr.llowa.server.groupchat.GroupTargetType;
import kr.llowa.server.meetup.MeetupDtos.Member;
import kr.llowa.server.meetup.MeetupDtos.MeetupDetail;
import kr.llowa.server.meetup.MeetupDtos.MeetupItem;
import kr.llowa.server.meetup.MeetupDtos.MeetupRequest;
import kr.llowa.server.user.User;
import kr.llowa.server.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MeetupService {

    private final MeetupRepository meetupRepository;
    private final MeetupMemberRepository memberRepository;
    private final UserService userService;
    private final Clock clock;
    private final GroupChatRoomRepository groupChatRoomRepository;

    /** ALL: 진행 중(가까운 순) 다음에 종료(최근 순). */
    @Transactional(readOnly = true)
    public List<MeetupItem> list(MeetupStatusFilter filter) {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime startOfToday = today.atStartOfDay();
        List<Meetup> result = new ArrayList<>();
        if (filter != MeetupStatusFilter.CLOSED) {
            result.addAll(meetupRepository.findByScheduledAtGreaterThanEqualOrderByScheduledAtAscIdAsc(startOfToday,
                    ListLimits.first()));
        }
        if (filter != MeetupStatusFilter.ONGOING) {
            result.addAll(meetupRepository.findByScheduledAtLessThanOrderByScheduledAtDescIdDesc(startOfToday,
                    ListLimits.first()));
        }
        return result.stream().limit(ListLimits.MAX_LIST_SIZE).map(m -> MeetupItem.of(m, today)).toList();
    }

    @Transactional(readOnly = true)
    public MeetupDetail detail(long meetupId) {
        Meetup m = meetupRepository.findWithHostById(meetupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEETUP_NOT_FOUND));
        return MeetupDetail.of(m, LocalDate.now(clock));
    }

    @Transactional(readOnly = true)
    public List<Member> members(long meetupId) {
        Meetup m = get(meetupId);
        return memberRepository.findByMeetupOrderByJoinedAtAscIdAsc(m).stream().map(Member::of).toList();
    }

    @Transactional
    public long create(String uuid, MeetupRequest req) {
        User host = userService.getActive(uuid);
        var command = requireFuture(req.toCommand());
        Meetup m = meetupRepository.save(Meetup.create(host, command));
        memberRepository.save(new MeetupMember(m, host, LocalDateTime.now(clock)));
        return m.getId();
    }

    @Transactional
    public void update(String uuid, long meetupId, MeetupRequest req) {
        Meetup m = meetupRepository.findForUpdate(meetupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEETUP_NOT_FOUND));
        requireHost(m, uuid);
        if (m.statusOn(LocalDate.now(clock)) == MeetupStatus.CLOSED) {
            throw new BusinessException(ErrorCode.MEETUP_CLOSED);
        }
        m.update(requireFuture(req.toCommand()));
    }

    @Transactional
    public void delete(String uuid, long meetupId) {
        Meetup m = get(meetupId);
        requireHost(m, uuid);
        meetupRepository.delete(m); // 참가자는 FK ON DELETE CASCADE
        // 그룹 채팅방은 모임을 FK로 참조하지 않으므로(행사·모임 공용 테이블) 직접 지운다. 메시지는 CASCADE
        groupChatRoomRepository.deleteByTargetTypeAndTargetId(GroupTargetType.MEETUP, meetupId);
    }

    @Transactional
    public void join(String uuid, long meetupId) {
        User user = userService.getActive(uuid);
        Meetup m = meetupRepository.findForUpdate(meetupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEETUP_NOT_FOUND));
        if (memberRepository.existsByMeetupAndUser(m, user)) {
            throw new BusinessException(ErrorCode.ALREADY_JOINED);
        }
        m.addMember(LocalDate.now(clock));
        memberRepository.save(new MeetupMember(m, user, LocalDateTime.now(clock)));
    }

    @Transactional
    public void leave(String uuid, long meetupId) {
        User user = userService.getActive(uuid);
        Meetup m = meetupRepository.findForUpdate(meetupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEETUP_NOT_FOUND));
        if (m.getHost().getId().equals(user.getId())) {
            throw new BusinessException(ErrorCode.HOST_CANNOT_LEAVE);
        }
        // 끝난 모임의 참가 기록은 그대로 둔다
        if (m.statusOn(LocalDate.now(clock)) == MeetupStatus.CLOSED) {
            throw new BusinessException(ErrorCode.MEETUP_CLOSED);
        }
        MeetupMember member = memberRepository.findByMeetupAndUser(m, user)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_JOINED));
        memberRepository.delete(member);
        m.removeMember();
    }

    /** 생성·수정 모두 지난 일시는 받지 않는다(수정으로 종료된 모임을 되살리거나 과거로 옮기지 못하게). */
    private Meetup.MeetupCommand requireFuture(Meetup.MeetupCommand command) {
        if (command.scheduledAt().isBefore(LocalDateTime.now(clock))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        return command;
    }

    private Meetup get(long meetupId) {
        return meetupRepository.findById(meetupId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEETUP_NOT_FOUND));
    }

    private void requireHost(Meetup m, String uuid) {
        if (!m.isHostedBy(uuid)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }
}
